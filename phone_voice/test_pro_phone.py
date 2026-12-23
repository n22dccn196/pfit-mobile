import unittest

from pro_phone import step, translate


class ProPhoneTests(unittest.TestCase):
    def test_only_pro(self):
        for mode in (None, "flash", "plan", "dma"):
            with self.assertRaises(ValueError):
                step({"mode": mode})

    def test_tap(self):
        screen = {
            "width": 800,
            "height": 1340,
            "tree": [{"id": 4, "bounds": "100 200 700 400", "click": True}],
        }
        args = {"target": [500, 225]}
        self.assertEqual(translate(screen, "click", args), {"op": "tap", "target": 4})
        self.assertIsNone(translate(screen, "click", {"target": [10, 10]}))
        self.assertIsNone(translate(screen, "click", dict(**args, times=2)))
        self.assertIsNone(translate(screen, "run_adb_command", {}))

    def test_slow_inference_does_not_resend_receipt(self):
        from unittest.mock import Mock, patch

        task = Mock(identity=("task", "goal"), turn=1, waiting=False)
        task.pipe.poll.side_effect = [False, True]
        task.pipe.recv.return_value = {"op": "done"}
        data = {
            "mode": "pro",
            "task": "task",
            "goal": "goal",
            "tree": [],
            "package": "counter",
        }
        with patch("pro_phone.active", task):
            self.assertEqual(step(dict(data, turn=1))["op"], "observe")
            self.assertEqual(step(dict(data, turn=2))["op"], "done")
        task.pipe.send.assert_called_once()

    def test_changed_screen_rejects_delayed_action(self):
        from unittest.mock import Mock, patch

        task = Mock(identity=("task", "goal"), turn=1, waiting=False)
        task.pipe.poll.side_effect = [False, True]
        task.pipe.recv.return_value = {"op": "tap", "target": 0}
        data = {"mode": "pro", "task": "task", "goal": "goal", "tree": []}
        with patch("pro_phone.active", task):
            step(dict(data, turn=1, package="counter"))
            self.assertEqual(step(dict(data, turn=2, package="other"))["op"], "blocked")
        task.close.assert_called_once()

    def test_out_of_order_response_never_reaches_worker(self):
        from unittest.mock import Mock, patch

        task = Mock(identity=("task", "goal"), turn=3)
        with patch("pro_phone.active", task), self.assertRaises(ValueError):
            step({"mode": "pro", "task": "task", "goal": "goal", "turn": 2})
        task.pipe.send.assert_not_called()

    def test_internal_only(self):
        from pro_phone import internal_only

        internal_only("socket.connect", (None, ("127.0.0.1", 18191)))
        with self.assertRaises(PermissionError):
            internal_only("socket.connect", (None, ("192.0.2.1", 443)))

    def test_cancelled_target_reports_failure_to_same_graph(self):
        import asyncio
        from unittest.mock import Mock

        from pro_phone import Phone

        pipe = Mock()
        screen = {
            "width": 800,
            "height": 1340,
            "tree": [{"id": 0, "bounds": "100 200 700 400", "click": True}],
        }

        def cancelled():
            cmd = pipe.send.call_args.args[0]
            return {
                "history": [dict(cmd, result="cancelled: screen changed before action")]
            }

        pipe.recv.side_effect = cancelled
        response = asyncio.run(
            Phone(pipe, screen).call("click", {"target": [500, 225]})
        )
        self.assertFalse(response.ok)
        self.assertIn("cancelled", response.message)
        pipe.send.assert_called_once()
