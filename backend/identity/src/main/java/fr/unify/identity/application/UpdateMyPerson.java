package fr.unify.identity.application;

/** Données brutes de modification self-service du profil (nom, prénom, téléphone). */
public record UpdateMyPerson(String lastName, String firstName, String phone) {}
