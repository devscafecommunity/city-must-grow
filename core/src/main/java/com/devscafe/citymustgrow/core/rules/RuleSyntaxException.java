package com.devscafe.citymustgrow.core.rules;

/** A rule expression could not be parsed; the message points at the offending column. */
public final class RuleSyntaxException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    RuleSyntaxException(String source, int column, String problem) {
        super(problem + " at column " + (column + 1) + " in '" + source + "'");
    }
}
