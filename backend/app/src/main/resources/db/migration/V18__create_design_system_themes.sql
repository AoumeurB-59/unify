-- Catalogue administré des thèmes du design system (ADR 0041, ticket 01 du lot thèmes).
-- Quatre thèmes livrés sont disponibles dès l'installation : Papier & Encre (thème par défaut,
-- configuration vide identique aux défauts du code), Océan, Forêt et Améthyste. Chaque
-- configuration est un document JSONB objet de surcharge du schéma v1.
CREATE TABLE design_system_themes (
    key varchar(100) NOT NULL,
    label varchar(100) NOT NULL,
    built_in boolean NOT NULL DEFAULT false,
    is_default boolean NOT NULL DEFAULT false,
    config jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_design_system_themes PRIMARY KEY (key),
    CONSTRAINT ck_design_system_themes_key_format CHECK (key ~ '^[a-z0-9][a-z0-9-]*$'),
    CONSTRAINT ck_design_system_themes_label_not_blank CHECK (btrim(label) <> ''),
    CONSTRAINT ck_design_system_themes_config_object CHECK (jsonb_typeof(config) = 'object')
);

CREATE UNIQUE INDEX uq_design_system_themes_label_lower ON design_system_themes (lower(label));
CREATE UNIQUE INDEX uq_design_system_themes_single_default
    ON design_system_themes (is_default) WHERE is_default;

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE design_system_themes TO unify_app;

INSERT INTO design_system_themes (key, label, built_in, is_default, config) VALUES
    ('papier-encre', 'Papier & Encre', true, true, '{}'::jsonb),
    ('ocean', 'Océan', true, false, $theme$
{
      "schemaVersion": 1,
      "typography": {
        "latin": "inter",
        "arabic": "cairo",
        "mono": "geist-mono",
        "baseSize": 16,
        "headingWeight": 600
      },
      "shape": {
        "radius": 0.5
      },
      "light": {
        "brand": {
          "primary": "#0B6E99",
          "secondary": "#1F5FA8",
          "accent": "#9A3412",
          "onPrimary": "#FFFFFF",
          "onSecondary": "#FFFFFF",
          "onAccent": "#FFFFFF",
          "focus": "#0B6E99"
        },
        "neutral": {
          "background": "#F2F7FA",
          "surface": "#FFFFFF",
          "surfaceMuted": "#E3EEF4",
          "text": "#0C1F2C",
          "textMuted": "#465F70",
          "border": "#CFE0EA",
          "borderStrong": "#5C7686"
        },
        "semantic": {
          "danger": "#B42318",
          "dangerSurface": "#FEF3F2",
          "success": "#067647",
          "successSurface": "#ECFDF3",
          "warning": "#B54708",
          "warningSurface": "#FFFAEB",
          "info": "#175CD3",
          "infoSurface": "#EFF8FF"
        }
      },
      "dark": {
        "brand": {
          "primary": "#5CC8F0",
          "secondary": "#8AB4FF",
          "accent": "#F5B971",
          "onPrimary": "#04212E",
          "onSecondary": "#0A1B3D",
          "onAccent": "#3A1F05",
          "focus": "#5CC8F0"
        },
        "neutral": {
          "background": "#0A141B",
          "surface": "#11212C",
          "surfaceMuted": "#18303F",
          "text": "#E8F2F7",
          "textMuted": "#A5BECB",
          "border": "#274556",
          "borderStrong": "#7F9EAF"
        },
        "semantic": {
          "danger": "#FDA29B",
          "dangerSurface": "#3A1D1A",
          "success": "#6CE9A6",
          "successSurface": "#12331F",
          "warning": "#FEC84B",
          "warningSurface": "#3B2A08",
          "info": "#93C5FD",
          "infoSurface": "#10243E"
        }
      }
    }$theme$::jsonb),
    ('foret', 'Forêt', true, false, $theme$
{
      "schemaVersion": 1,
      "typography": {
        "latin": "geist",
        "arabic": "noto-sans-arabic",
        "mono": "geist-mono",
        "baseSize": 16,
        "headingWeight": 600
      },
      "shape": {
        "radius": 1
      },
      "light": {
        "brand": {
          "primary": "#166534",
          "secondary": "#3F6212",
          "accent": "#9A3412",
          "onPrimary": "#FFFFFF",
          "onSecondary": "#FFFFFF",
          "onAccent": "#FFFFFF",
          "focus": "#166534"
        },
        "neutral": {
          "background": "#F4F7F0",
          "surface": "#FFFFFF",
          "surfaceMuted": "#E7EFE0",
          "text": "#152218",
          "textMuted": "#46604C",
          "border": "#D4E0CB",
          "borderStrong": "#5F7A66"
        },
        "semantic": {
          "danger": "#B42318",
          "dangerSurface": "#FEF3F2",
          "success": "#067647",
          "successSurface": "#ECFDF3",
          "warning": "#B54708",
          "warningSurface": "#FFFAEB",
          "info": "#175CD3",
          "infoSurface": "#EFF8FF"
        }
      },
      "dark": {
        "brand": {
          "primary": "#86E0A0",
          "secondary": "#C5D98B",
          "accent": "#F2A65A",
          "onPrimary": "#052B14",
          "onSecondary": "#1E2A07",
          "onAccent": "#3A1F05",
          "focus": "#86E0A0"
        },
        "neutral": {
          "background": "#0D1510",
          "surface": "#142019",
          "surfaceMuted": "#1D2E23",
          "text": "#EDF5EC",
          "textMuted": "#A8BEB0",
          "border": "#2D4335",
          "borderStrong": "#7D9B86"
        },
        "semantic": {
          "danger": "#FDA29B",
          "dangerSurface": "#3A1D1A",
          "success": "#6CE9A6",
          "successSurface": "#12331F",
          "warning": "#FEC84B",
          "warningSurface": "#3B2A08",
          "info": "#93C5FD",
          "infoSurface": "#10243E"
        }
      }
    }$theme$::jsonb),
    ('amethyste', 'Améthyste', true, false, $theme$
{
      "schemaVersion": 1,
      "typography": {
        "latin": "inter",
        "arabic": "ibm-plex-sans-arabic",
        "mono": "geist-mono",
        "baseSize": 17,
        "headingWeight": 500
      },
      "shape": {
        "radius": 0.75
      },
      "light": {
        "brand": {
          "primary": "#6D28D9",
          "secondary": "#9A3412",
          "accent": "#0C6B63",
          "onPrimary": "#FFFFFF",
          "onSecondary": "#FFFFFF",
          "onAccent": "#FFFFFF",
          "focus": "#6D28D9"
        },
        "neutral": {
          "background": "#F8F4F7",
          "surface": "#FFFFFF",
          "surfaceMuted": "#EFE6F0",
          "text": "#221528",
          "textMuted": "#5E4A68",
          "border": "#E1D3E4",
          "borderStrong": "#80678D"
        },
        "semantic": {
          "danger": "#B42318",
          "dangerSurface": "#FEF3F2",
          "success": "#067647",
          "successSurface": "#ECFDF3",
          "warning": "#A63F06",
          "warningSurface": "#FFFAEB",
          "info": "#175CD3",
          "infoSurface": "#EFF8FF"
        }
      },
      "dark": {
        "brand": {
          "primary": "#C4A7FF",
          "secondary": "#F0B27A",
          "accent": "#5EEAD4",
          "onPrimary": "#220E4A",
          "onSecondary": "#3B1F05",
          "onAccent": "#042F2E",
          "focus": "#C4A7FF"
        },
        "neutral": {
          "background": "#120D17",
          "surface": "#1A1220",
          "surfaceMuted": "#261B2E",
          "text": "#F4ECF8",
          "textMuted": "#BCA9C8",
          "border": "#3A2C44",
          "borderStrong": "#927CA0"
        },
        "semantic": {
          "danger": "#FDA29B",
          "dangerSurface": "#3A1D1A",
          "success": "#6CE9A6",
          "successSurface": "#12331F",
          "warning": "#FEC84B",
          "warningSurface": "#3B2A08",
          "info": "#93C5FD",
          "infoSurface": "#10243E"
        }
      }
    }$theme$::jsonb);

-- Permissions d'administration du design system : détenues par le seul Profil Administrateur et
-- retirables dans la matrice (non protégées).
INSERT INTO profile_permissions (profile, module, feature, action) VALUES
    ('ADMINISTRATEUR', 'identity', 'design-system', 'READ'),
    ('ADMINISTRATEUR', 'identity', 'design-system', 'UPDATE');

-- Événements d'audit des mutations du catalogue de thèmes.
ALTER TABLE audit_logs DROP CONSTRAINT ck_audit_logs_event_type;
ALTER TABLE audit_logs ADD CONSTRAINT ck_audit_logs_event_type CHECK (event_type IN (
    'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
    'ACCESS_DENIED',
    'PERMISSION_MATRIX_UPDATED',
    'INVITATION_SENT',
    'INVITATION_RESENT',
    'INVITATION_ACCEPTED',
    'ACCOUNT_CREATED',
    'ACCOUNT_PROFILES_CHANGED',
    'ACCOUNT_DISABLED',
    'ACCOUNT_REACTIVATED',
    'ACCOUNT_SESSIONS_REVOKED',
    'ACCOUNT_DELETED',
    'PERSON_ANONYMIZED',
    'PERSON_UPDATED',
    'PERSON_EMAIL_CHANGE_REQUESTED',
    'PERSON_EMAIL_CHANGE_CANCELLED',
    'LOGIN_SUCCEEDED',
    'LOGIN_FAILED',
    'MFA_ENABLED',
    'MFA_DISABLED',
    'RECOVERY_CODE_USED',
    'PASSWORD_RESET',
    'DESIGN_SYSTEM_THEME_IMPORTED',
    'DESIGN_SYSTEM_THEME_DELETED',
    'DESIGN_SYSTEM_DEFAULT_THEME_CHANGED'
));
