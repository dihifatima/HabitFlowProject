// AccountBlockedException.java
package org.emsi.HabitFlowProject.exception;

public class AccountBlockedException extends RuntimeException {
    public AccountBlockedException(String message) {
        super(message);
    }
}