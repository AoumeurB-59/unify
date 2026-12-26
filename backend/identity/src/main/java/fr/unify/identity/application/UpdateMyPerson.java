package fr.unify.identity.application;

import java.time.LocalDate;

/**
 * Données brutes de modification self-service du profil (nom, prénom, date de naissance,
 * téléphone).
 */
public record UpdateMyPerson(
    String lastName, String firstName, LocalDate birthDate, String phone) {}
