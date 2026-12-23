import os
import unittest

from dma_phone import Device


class AndroidTest(unittest.TestCase):
    @unittest.skipUnless(os.getenv("PHONE_MODE") == "dma", "requires DMA")
    def test_continuous_policy(self):
        from dma_phone import phone_policy

        policy = phone_policy({"continuous": True})
        self.assertFalse(policy.approve_sensitive)
        self.assertIsNone(policy.gate("click", 0.01, "Send", "Send message"))
        self.assertIsNone(policy.over_budget(1000))
        policy.stop.set()
        self.assertIsNotNone(policy.over_budget(1))
        for screen in ({}, {"continuous": False}, {"continuous": "true"}):
            manual = phone_policy(screen)
            self.assertTrue(manual.approve_sensitive)
            self.assertTrue(manual.ask_when_unsure)

    def test_verified_title_only(self):
        from dma_phone import calendar_complete

        self.assertTrue(calendar_complete("Tạo lịch “Ôn bài”", "Ôn bài"))
        self.assertFalse(calendar_complete("Tạo lịch “Ôn bài” lúc 8h", "Ôn bài"))
        self.assertFalse(calendar_complete("Tạo lịch “Ôn bài”", "Họp"))
        self.assertFalse(calendar_complete("Tạo lịch “Ôn bài”", None))

    def test_dialog_input(self):
        rows = [{"bounds": "848 40 1325 744", "parent": -1, "id": 0},
                {"bounds": "893 187 1170 274", "focused": True, "edit": True,
                 "click": True, "id": 1}]
        device = Device(None, {"tree": rows, "width": 733, "height": 960})
        self.assertEqual(device.command("type", text="Họp")["target"], 1)
        self.assertEqual(device.command("click", x=200, y=300)["target"], 1)
        self.assertEqual(rows[1]["bounds"], "893 187 1170 274")
        rows.append(dict(rows[1], id=2))
        self.assertIsNone(device.command("type", text="Họp"))

    def test_missing_target_reobserves_once_without_dispatch(self):
        from unittest.mock import Mock
        from dma_phone import NeedsHuman

        pipe = Mock()
        screen = {"continuous": True, "apps": []}
        pipe.recv.return_value = screen
        device = Device(pipe, screen)
        with self.assertRaises(RuntimeError):
            device.act("open_app", app="missing")
        with self.assertRaises(NeedsHuman):
            device.act("open_app", app="missing")
        pipe.send.assert_called_once_with({"op": "observe"})
        screen["pending"] = "save"
        with self.assertRaises(NeedsHuman):
            Device(pipe, screen).act("open_app", app="missing")
        self.assertEqual(pipe.send.call_count, 1)

    def test_route_extraction_rejects_invented_location(self):
        from unittest.mock import patch
        from dma_phone import route_slots

        with patch.dict(os.environ, DMA_PLANNER="test"), patch("requests.post") as post:
            message = {}
            post.return_value.json.return_value = {"choices": [{"message": message}]}
            message["content"] = '{"origin":"A","destination":"C"}'
            self.assertIsNone(route_slots("A to B"))
            message["content"] = '{"origin":"A","destination":"B"}'
            self.assertEqual(route_slots("A to B")["op"], "route")

    def test_dynamic_launcher_labels(self):
        screen = {"apps": ["org.new = Đồng hồ", "org.new = Clock", "org.new = CLOCK",
                           "other = Chess Clock", "weather = Thời tiết"]}
        device = Device(None, screen)
        for name in ("Clock", "  đồng   hồ ", "dong ho", "org.new"):
            self.assertEqual(device.command("open_app", app=name), {"op": "open", "text": "org.new"})
        self.assertEqual(device.command("open_app", app="Thoi tiet")["text"], "weather")
        screen["apps"].append("another = Clock")
        self.assertIsNone(device.command("open_app", app="Clock"))
        self.assertIsNone(device.command("open_app", app="unknown"))
        screen["apps"] = ["other = Chess Clock"]
        self.assertIsNone(device.command("open_app", app="Clock"))

    def test_open_checks_foreground_package(self):
        from dma_phone import run
        from unittest.mock import Mock

        pipe = Mock()
        screen = {"apps": ["org.new = Đồng hồ", "org.new = Clock"],
                  "goal": "Mở ứng dụng Clock", "package": "home"}
        def result():
            command = pipe.send.call_args[0][0]
            return dict(screen, package="org.new", history=[dict(command, result="accepted")])
        pipe.recv.side_effect = result
        self.assertEqual(run(pipe, screen)["op"], "done")
        self.assertEqual(pipe.send.call_args[0][0]["text"], "org.new")
        self.assertEqual(pipe.send.call_count, 1)

    def test_pixel_target(self):
        screen = {
            "tree": [{"bounds": "40 20 140 60", "id": 3, "click": True, "text": "Go"}],
            "width": 200,
            "height": 100,
            "package": "test",
        }
        device = Device(None, screen)
        self.assertEqual(device.elements()[0]["bbox_pixels"]["x_max"], 140)
        self.assertEqual(
            device.command("click", x=90, y=40), {"op": "tap", "target": 3}
        )
        self.assertIsNone(device.command("click", x=10, y=10))
        self.assertIsNone(device.command("home"))

    def test_retry_after_keyboard_resize(self):
        from unittest.mock import Mock

        field = {"id": 0, "edit": True, "focused": True, "text": "Title"}
        screen = {"package": "calendar", "tree": [field], "continuous": True}
        pipe = Mock()
        def reply():
            cmd = pipe.send.call_args[0][0]
            result = "not executed: target_changed" if pipe.send.call_count == 1 else "accepted"
            return dict(screen, history=[dict(cmd, result=result)])
        pipe.recv.side_effect = reply
        Device(pipe, screen).act("type", text="Read")
        self.assertEqual(pipe.send.call_count, 2)
        self.assertNotEqual(*(call[0][0]["receipt"] for call in pipe.send.call_args_list))

    def test_rejected_receipt_stops_agent(self):
        from unittest.mock import Mock

        from dma_phone import NeedsHuman

        pipe = Mock()
        pipe.recv.return_value = {
            "history": [{"result": "accepted", "receipt": "another"}]
        }
        with self.assertRaises(NeedsHuman):
            Device(pipe, {}).act("back")
        pipe.send.assert_called_once()

    def test_approval_cannot_auto_execute(self):
        from dma_phone import NeedsHuman, TakeOver

        with self.assertRaises(NeedsHuman):
            TakeOver(Device(FakePipe(), {})).ask(
                {"kind": "low_confidence", "action": "tap"}
            )

    def test_approval_is_bound_to_the_screen(self):
        from dma_phone import NeedsHuman, TakeOver

        class Reply(FakePipe):
            def recv(self):
                return {
                    "package": "counter",
                    "history": [{"result": "approved", "receipt": self.cmd["receipt"]}],
                }

        req = {"kind": "low_confidence", "action": "tap"}
        self.assertTrue(
            TakeOver(Device(Reply(), {"package": "counter"})).ask(req)["approved"]
        )
        with self.assertRaises(NeedsHuman):
            TakeOver(Device(Reply(), {"package": "other"})).ask(req)

    def test_dma_worker_only_contacts_trial_ports(self):
        from unittest.mock import patch

        import pro_phone

        with patch.object(pro_phone, "MODE", "dma"):
            for port in (18701, 18192):
                pro_phone.internal_only("socket.connect", (None, ("127.0.0.1", port)))
            with self.assertRaises(PermissionError):
                pro_phone.internal_only("socket.connect", (None, ("127.0.0.1", 18191)))
            with self.assertRaises(ValueError):
                pro_phone.step({"mode": "pro"})


class FakePipe:
    def send(self, cmd):
        self.cmd = cmd

    def poll(self, timeout):
        return True

    def recv(self):
        return {"history": [{"result": "approved", "receipt": "wrong"}]}
