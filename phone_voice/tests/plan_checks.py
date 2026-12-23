import unittest
from mobile_plan import step

class PlanTests(unittest.TestCase):
    def setUp(self):
        self.data = dict(goal="Test", tree=[{"text":"Demo"}], apps=[],
                         image="/9j/2Q==", package="demo", history=[])

    def test_late_completion(self):
        self.data.update(history=[{"op":"tap"}],plan="- [/] Test")
        self.assertEqual(step(self.data,lambda *_:"DONE")["op"],"done")

    def test_unfinished_ledger_cannot_pass(self):
        self.data.update(history=[{"op":"tap"}],plan="- [/] Test")
        self.assertNotEqual(step(self.data,lambda *_:"- [ ] Test\nDONE ok")["op"],"done")

    def test_new_goal_cannot_inherit_completion(self):
        self.assertNotEqual(step(self.data,lambda *_:"DONE ok")["op"],"done")

    def test_out_of_bounds(self):
        results=iter(["- [/] Test",dict(op="tap",target=99)])
        with self.assertRaises(ValueError):
            step(self.data,lambda *_:next(results))

    def test_help(self):
        self.assertEqual(step(self.data,lambda *_:"HELP Chọn ứng dụng")["op"],"blocked")

    def test_unverified_write(self):
        self.data["pending"]="pending"
        result=step(self.data,lambda *_:"DONE")
        self.assertEqual(result["writeResult"],"unknown")

    def test_do_not_repeat_an_unverified_single_press(self):
        self.data.update(goal="Tap Demo once", plan="- [/] Tap Demo",
                         history=[dict(op="tap",result="accepted",element={"text":"Demo"})])
        results=iter(["CONTINUE","- [/] Tap Demo",dict(op="tap",target=0)])
        self.assertEqual(step(self.data,lambda *_:next(results))["op"],"blocked")

    def test_fresh_observation_verifies_previous_effect(self):
        self.data.update(plan="- [/] Change value",history=[dict(op="tap",result="accepted")],
                         previous_labels=["before"])
        def verify(prompt, evidence):
            self.assertEqual(evidence["previous_visible_labels"],["before"])
            self.assertNotIn("apps",evidence)
            return "DONE"
        self.assertEqual(step(self.data,verify)["op"],"done")

    def test_wait_does_not_authorize_another_single_press(self):
        self.data.update(goal="Tap Demo once", plan="- [/] Tap Demo",
                         history=[dict(op="tap", result="accepted", element={"text":"Demo"}),
                                  dict(op="wait")])
        results = iter(["CONTINUE", "- [/] Tap Demo", dict(op="tap", target=0)])
        self.assertEqual(step(self.data, lambda *_: next(results))["op"], "blocked")

    def test_reordered_screen_does_not_repeat_press(self):
        self.data.update(goal="Tap Demo once", plan="- [/] Tap Demo",
                         tree=[dict(id=0,text="Header"), dict(id=1,text="Demo",bounds=[0,1])],
                         history=[dict(op="tap",result="accepted",element=dict(id=0,text="Demo",bounds=[1,2]))])
        results = iter(["CONTINUE", "- [/] Tap Demo", dict(op="tap", target=1)])
        self.assertEqual(step(self.data, lambda *_: next(results))["op"], "blocked")

    def test_empty_search_form_is_not_a_result(self):
        for goal in ("Search for classical music", "Mở ứng dụng và tìm nhạc"):
            self.data.update(goal=goal, plan="- [/] Search", tree=[dict(edit=True, text="Search")],
                             history=[dict(op="tap",result="accepted")])
            answers=iter(["DONE", "- [/] Type query",dict(op="type",target=0,text="music")])
            self.assertEqual(step(self.data,lambda *_:next(answers))["op"],"type")

    def test_directions_require_more_than_destination_input(self):
        self.data.update(goal="Show directions to the station", plan="- [/] Route",
                         tree=[dict(edit=True,text="station")],
                         history=[dict(op="type",result="accepted",text="station")])
        answers=iter(["DONE", "- [/] Submit destination",dict(op="enter",target=0)])
        self.assertEqual(step(self.data,lambda *_:next(answers))["op"],"enter")

    def test_playback_ad_is_not_requested_media(self):
        self.data.update(goal="Play the first video", plan="- [/] Play",
                         tree=[dict(text="Được tài trợ"), dict(text="Truy cập trang của nhà quảng cáo")],
                         history=[dict(op="tap",result="accepted")])
        answers=iter(["DONE", "- [/] Wait for playback",dict(op="wait")])
        self.assertEqual(step(self.data,lambda *_:next(answers))["op"],"wait")

    def test_generic_edit_in_source_app_is_not_search(self):
        self.data.update(goal="Open Music and search for jazz", tree=[dict(edit=True,text="Draft")])
        def ask(prompt, observation, *tools):
            if tools:
                return dict(op="open",text="local.music")
            self.assertNotIn("submit the intended",prompt)
            return "- [/] Open Music"
        self.assertEqual(step(self.data, ask)["op"], "open")

    def test_refocusing_query_is_not_submission(self):
        self.data.update(goal="Search for radio", plan="- [/] Submit", tree=[dict(edit=True,text="radio")],
                         history=[dict(op="type",result="accepted"),
                                  dict(op="tap",result="accepted",element=dict(edit=True,text="radio"))])
        answers=iter(["DONE", "- [/] Submit",dict(op="enter",target=0)])
        self.assertEqual(step(self.data,lambda *_:next(answers))["op"],"enter")

    def test_search_button_requires_current_query(self):
        from mobile_plan import awaiting_query
        self.data.update(goal="Search for radio", tree=[dict(edit=True)])
        typed = dict(op="type", result="accepted")
        button = dict(op="tap", result="accepted", element=dict(label="Search"))
        self.data["history"] = [typed, button]
        self.assertFalse(awaiting_query(self.data))
        self.data["history"] = [typed, dict(op="open",result="accepted"), button]
        self.assertTrue(awaiting_query(self.data))

    def test_route_input_only(self):
        self.data.update(goal="Open Google Maps and show directions to Ben Thanh Market",
                         package="com.google.android.apps.maps", plan="- [/] Find route",
                         tree=[dict(text="Ben Thanh Market",edit=True)],
                         history=[dict(op=op,result="accepted") for op in ("tap","tap","type","type")])
        answers=iter(["DONE", "DONE Route ready", dict(op="enter",target=0)])
        result=step(self.data,lambda *_:next(answers))
        self.assertEqual(result["op"],"enter")

    def test_fresh_pending_only_plan_starts_first_milestone(self):
        answers=iter(["- [ ] Open player\n- [ ] Search\n- [ ] Play",
                      dict(op="open",text="local.player")])
        result=step(self.data,lambda *_:next(answers))
        self.assertEqual(result["op"],"open")
        self.assertEqual(result["plan"].splitlines()[0],"- [/] Open player")

    def test_pending_only_replan_never_restarts_previous_steps(self):
        self.data.update(plan="- [/] Open player", history=[dict(op="open",result="accepted")])
        answers=iter(["CONTINUE","- [ ] Open player"])
        self.assertEqual(step(self.data, lambda *_:next(answers))["op"], "blocked")

    def test_launch_alone_does_not_complete_search(self):
        self.data.update(goal="Open player and search for music", plan="- [/] Search",
                         history=[dict(op="open",result="accepted")])
        answers=iter(["DONE","- [/] Search",dict(op="tap",target=0)])
        self.assertEqual(step(self.data,lambda *_:next(answers))["op"],"tap")
