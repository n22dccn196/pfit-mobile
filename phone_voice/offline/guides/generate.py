"""Expand reviewed guides into replay inputs. Never dispatch generated actions."""
import itertools
import json
from pathlib import Path
from string import Formatter

SAMPLES = {
    "time": ["06:35", "7 giờ 15", "8 giờ rưỡi"],
    "date": ["ngày mai", "thứ Hai tuần sau"],
    "day_part": ["sáng", "tối"],
    "origin": ["Dinh Độc Lập", "Chợ Bến Thành"],
    "destination": ["Chợ Bến Thành", "Dinh Độc Lập", "Bưu điện Thành phố"],
    "text": ["chuẩn bị tài liệu", "mang theo sạc và thẻ sinh viên"],
    "title": ["Đồ án", "Việc cần làm"],
    "app": ["Đồng hồ", "Cài đặt", "Máy ảnh"],
}


def examples(guides):
    seen = set()
    for g in guides:
        if not g["verification"] or g["id"] in seen:
            raise ValueError(g["id"])
        seen.add(g["id"])
        required = {k for k, v in g["slots"].items() if v["required"]}
        for template in g["utterances"]:
            fields = [f for _, f, _, _ in Formatter().parse(template) if f]
            if not required <= set(fields) <= set(g["slots"]):
                raise ValueError(template)
            values = [g["slots"][k].get("values") or SAMPLES[k] for k in fields]
            for combination in itertools.product(*values):
                args = dict(zip(fields, combination))
                if "origin" in args and args["origin"] == args["destination"]:
                    continue
                yield {"guide": g["id"], "utterance": template.format(**args),
                       "slots": args, "verification": g["verification"]}


if __name__ == "__main__":
    library = json.loads(Path(__file__).with_name("starter_vi.json").read_text())
    for case in examples(library["guides"]):
        print(json.dumps(case, ensure_ascii=False))
