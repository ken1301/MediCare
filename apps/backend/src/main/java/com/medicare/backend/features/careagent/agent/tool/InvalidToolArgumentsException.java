package com.medicare.backend.features.careagent.agent.tool;

/** The message is a Vietnamese hint the model can act on; it never quotes the argument it received. */
class InvalidToolArgumentsException extends RuntimeException {

    InvalidToolArgumentsException(String hint) {
        super(hint);
    }
}
