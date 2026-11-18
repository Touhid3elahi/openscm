package com.openscm.identity;

/** Provides the identifier of the currently authenticated user. */
public interface CurrentUserProvider {

    String currentUser();
}
