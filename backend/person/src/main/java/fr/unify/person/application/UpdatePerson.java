package fr.unify.person.application;

import java.time.LocalDate;

/** Données brutes de modification des champs éditables d'une Personne, avant validation. */
public record UpdatePerson(String lastName, String firstName, LocalDate birthDate, String phone) {}
