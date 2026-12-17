package org.emsi.HabitFlowProject.exception;

public class CategoryAlreadyExistsException extends RuntimeException {
    public CategoryAlreadyExistsException(String name) {
        super("A category named '" + name + "' already exists");
    }
}
