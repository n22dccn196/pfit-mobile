"""Minimal mobile-use lifecycle for the injected Android device, without desktop drivers."""


class Agent:
    @classmethod
    def register(cls, name):
        return lambda agent: agent

    def __init__(self, max_steps=40, **kwargs):
        self.max_steps = max_steps

    def _init_data(self, goal=""):
        self.goal = goal
        self.curr_step_idx = 0

    def set_max_steps(self, max_steps):
        self.max_steps = max_steps
