package com.company.vendordoc.common.exception;

/**
 * Thrown when an illegal lifecycle state transition is attempted on an entity.
 */
public class InvalidStateTransitionException extends BaseException {

    public InvalidStateTransitionException(String message) {
        super(ErrorCode.INVALID_STATE_TRANSITION, message);
    }

    public InvalidStateTransitionException(String entityName, Object currentState, Object targetState) {
        super(
                ErrorCode.INVALID_STATE_TRANSITION,
                String.format("Invalid state transition for %s: cannot transition from %s to %s", entityName, currentState, targetState)
        );
    }
}
