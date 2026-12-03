package com.smartjobs.job;

/** Thrown when no job source could be searched. Collection never falls back to invented jobs. */
public class JobCollectionException extends RuntimeException {
    public JobCollectionException(String message) {
        super(message);
    }
}
