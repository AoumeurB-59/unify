-- Permission de modification des informations d'une Personne (ADR 0021, ticket 02 du lot
-- modification-personne). Seul le Profil Administrateur la détient par défaut ; elle peut
-- ensuite être attribuée ou retirée dans la matrice des permissions.
INSERT INTO profile_permissions (profile, module, feature, action)
VALUES ('ADMINISTRATEUR', 'person', 'person', 'UPDATE');
