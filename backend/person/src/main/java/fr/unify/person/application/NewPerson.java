package fr.unify.person.application;

import java.time.LocalDate;

/** Données brutes de création d'une Personne, avant validation et normalisation du domaine. */
public record NewPerson(
    String lastName, String firstName, LocalDate birthDate, String email, String phone) {}
