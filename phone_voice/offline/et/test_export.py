import unittest
from pathlib import Path

from export_ffn import read_input


class InputTest(unittest.TestCase):
    def test_checkpoint_vector_matches_python_reference(self):
        import torch

        model, x, reference = read_input(Path("out/offline/ffn16.bin"))
        with torch.no_grad():
            torch.testing.assert_close(model(x), reference, atol=1e-4, rtol=1e-4)

    def test_rejects_unrelated_fixture(self):
        with self.assertRaisesRegex(ValueError, "Unexpected DMA"):
            read_input(Path(__file__))
