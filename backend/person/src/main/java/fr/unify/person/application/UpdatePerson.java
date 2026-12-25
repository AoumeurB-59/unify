package fr.unify.person.application;

/** Données brutes de modification des champs éditables d'une Personne, avant validation. */
public record UpdatePerson(String lastName, String firstName, String phone) {}
