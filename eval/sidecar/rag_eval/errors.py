"""What can stop a run or leave one question unscored."""


class EvalError(Exception):
    pass


class InputError(EvalError):
    """Bad input or configuration. The message is safe to print."""


class CredentialsRejected(EvalError):
    """A key was refused, so every later call would fail too."""


class RunLimitReached(EvalError):
    """The run has sent as many judge requests as it may."""


class QuestionError(EvalError):
    """One question could not be asked or scored."""

    def __init__(self, code: str):
        super().__init__(code)
        self.code = code
