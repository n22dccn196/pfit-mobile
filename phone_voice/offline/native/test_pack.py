import unittest

import torch
from pack import q4


class PackTest(unittest.TestCase):
    def test_nibbles_and_zero(self):
        w = torch.tensor(
            [[8.0, -7.0] + [0.0] * 14 + [4.0, -2.0] + [0.0] * 14, [0.0] * 32]
        )
        packed = q4(w)
        self.assertEqual(tuple(packed.shape), (2, 18))
        self.assertEqual(packed[0, :4].tolist(), [0, 188, 64, 175])
        self.assertEqual(packed[1, 2:].tolist(), [136] * 16)
