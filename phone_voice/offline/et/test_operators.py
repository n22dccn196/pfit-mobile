import unittest

import torch
from operators_dma import Attention, Pointer, attention_mask


class OperatorsTest(unittest.TestCase):
    def test_set_and_pointer(self):
        mask = attention_mask("full", 260)
        self.assertTrue(mask[0, 259] and mask[259, 0] and mask[259, 256])
        self.assertFalse(mask[259, 255] or mask[255, 259])
        op = Pointer()
        probs = op(torch.zeros(op.size))
        self.assertTrue((probs[..., 1::3] == 0).all())
        torch.testing.assert_close(probs.sum(-1), torch.ones(1, 2))

    def test_window_boundary(self):
        mask = attention_mask("sliding", 260)
        self.assertEqual(mask[-1].sum(), 256)
        self.assertFalse(mask[259, 3])
        self.assertTrue(mask[259, 4])
        self.assertFalse(mask[0, 1])

    def test_attention_reference(self):
        for mode in ("full", "sliding", "vision"):
            op = Attention(mode)
            x = torch.randn(op.size)
            torch.testing.assert_close(op(x), op.reference(x), atol=1e-5, rtol=1e-4)

    def test_last_tile(self):
        from operators_dma import AttentionTile

        op = AttentionTile(5439)
        x = torch.randn(op.size)
        torch.testing.assert_close(op(x), op.reference(x), atol=1e-5, rtol=1e-4)
