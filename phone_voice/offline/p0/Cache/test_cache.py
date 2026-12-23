import unittest
from cache import MappingKey, SessionCache

class CacheTests(unittest.TestCase):
    def test_mapping_reused_only_for_same_identity(self):
        c=SessionCache(); calls=[]
        f=lambda: calls.append(1) or object()
        a=MappingKey('model-a','ggml-b6000','neon')
        x=c.mapped(a,f); self.assertIs(c.mapped(a,f),x); self.assertEqual(len(calls),1)
        c.mapped(MappingKey('model-b','ggml-b6000','neon'),f)
        self.assertEqual(len(calls),2)

    def test_projector_exact_screen_reuse_and_invalidation(self):
        c=SessionCache(); calls=[]
        f=lambda: calls.append(1) or ('projected',len(calls))
        x=c.projector(b'screen 1','resize352-rgb','m1',f)
        self.assertEqual(c.projector(b'screen 1','resize352-rgb','m1',f),x)
        c.projector(b'screen 2','resize352-rgb','m1',f)
        c.projector(b'screen 1','resize720-rgb','m1',f)
        c.projector(b'screen 1','resize352-rgb','m2',f)
        self.assertEqual(len(calls),4)
        self.assertEqual(c.projector_hits,1)

    def test_clear_drops_session_state(self):
        c=SessionCache(); c.projector(b'x','p','m',lambda: 1); c.clear()
        self.assertEqual(c.projector(b'x','p','m',lambda: 2),2)

if __name__=='__main__': unittest.main()
