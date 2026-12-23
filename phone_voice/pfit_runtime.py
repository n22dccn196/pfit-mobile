"""Load the external Python runtime by its project metadata."""
from importlib import import_module
from pathlib import Path
import os
import sys
import tomllib


def package_name(metadata):
    name = tomllib.loads(metadata)["project"]["name"].replace("-", "_")
    if not name.isidentifier():
        raise ValueError("Expected a Python package name in runtime metadata")
    return name


if __name__ == "__main__":
    print(package_name(sys.stdin.read()))
else:
    root = Path(os.environ.get("PFIT_RUNTIME_DIR", Path(sys.prefix).parent))
    package = package_name((root / "pyproject.toml").read_text(encoding="utf-8"))

    def component(module):
        return import_module(f"{package}.{module}")

    def context_type():
        return getattr(component("context"), package.title() + "Context")
