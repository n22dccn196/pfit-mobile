import unittest
from report import screen_evidence


class EvidenceTest(unittest.TestCase):
    def test_battery(self):
        activity = "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity"
        self.assertTrue(screen_evidence("battery", activity, ["Pin", "99%"], level=99))
        self.assertFalse(screen_evidence("battery", activity, ["Pin", "99%"], level=9))
        self.assertFalse(screen_evidence("battery", "other/app", ["Pin", "99%"], level=99))

    def test_detail(self):
        screen = "com.android.settings/com.android.settings.SubSettings"
        self.assertTrue(screen_evidence("display", screen, ["Màn hình", "Độ sáng"], slider=True))
        self.assertFalse(screen_evidence("display", screen, ["Màn hình"]))

    def test_calculator(self):
        app = "com.sec.android.app.popupcalculator/.Calculator"
        self.assertTrue(screen_evidence("calculator", app, ["4.500 Kết quả tính toán"], answer=4500))
        self.assertFalse(screen_evidence("calculator", app, ["14.500"], answer=4500))

    def test_destination_only(self):
        from bench import destination_evidence
        activity = "com.android.settings/com.android.settings.SubSettings"
        def item(text, pkg="com.android.settings", **attrs):
            return dict(package=pkg, text=text, **attrs)
        nodes = [item("", **{"class":"android.widget.SeekBar"}), item("Màn hình"), item("Độ sáng", "com.android.systemui")]
        self.assertFalse(destination_evidence("display", activity, nodes))
        self.assertFalse(destination_evidence("display", activity, nodes + [item("Độ sáng", pane="left")]))
        self.assertTrue(destination_evidence("display", activity, nodes + [item("Độ sáng")]))
        self.assertFalse(destination_evidence("battery", activity,
                         [item("Pin"), item("99%", "com.android.systemui")], level=99))
        self.assertFalse(destination_evidence("battery", activity,
                         [item("Pin"), item("99%")], level=99))
        calc = "com.sec.android.app.popupcalculator"
        self.assertFalse(destination_evidence("calculator", calc+"/.Calculator",
                         [item("4.500", calc)], answer=4500))
        self.assertTrue(destination_evidence("calculator", calc+"/.Calculator",
                        [item("4.500 Kết quả tính toán", calc,
                              **{"resource-id":calc+":id/calc_edt_formula"})], answer=4500))
        self.assertFalse(destination_evidence("calculator", calc+"/.Calculator",
                         [item("4500", calc, **{"resource-id":calc+":id/calc_edt_formula"})],
                         answer=4500))

    def test_android_xml(self):
        from verify_device import detail_nodes
        from bench import destination_evidence
        from xml.etree import ElementTree
        def check(title, slider):
            xml = f'''<hierarchy>
              <node bounds="[0,0][400,800]"><node text="Màn hình"/></node>
              <node bounds="[400,0][1340,800]">
                <node text="{title}"/><node text="Độ sáng"/><node class="{slider}"/>
              </node></hierarchy>'''
            tree = ElementTree.fromstring(xml.replace('<node ', '<node package="com.android.settings" '))
            return destination_evidence("display", "com.android.settings/.SubSettings",
                                        detail_nodes(tree))
        self.assertFalse(check("Khác", "android.widget.SeekBar"))
        self.assertFalse(check("Màn hình", "android.widget.TextView"))
        self.assertTrue(check("Màn hình", "android.widget.SeekBar"))
