package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AccountAlreadyActiveException;
import fr.unify.identity.application.AccountAlreadyDisabledException;
import fr.unify.identity.application.AccountNotFoundException;
import fr.unify.identity.application.AccountSubjectConflictException;
import fr.unify.identity.application.AccountValidationException;
import fr.unify.identity.application.DesignSystemFontNotFoundException;
import fr.unify.identity.application.DesignSystemFontValidationException;
import fr.unify.identity.application.DesignSystemThemeNotFoundException;
import fr.unify.identity.application.DesignSystemThemeValidationException;
import fr.unify.identity.application.FontBuiltInException;
import fr.unify.identity.application.FontInUseException;
import fr.unify.identity.application.FontKeyAlreadyExistsException;
import fr.unify.identity.application.FontLabelAlreadyExistsException;
import fr.unify.identity.application.FontNotFoundException;
import fr.unify.identity.application.IdentityProviderException;
import fr.unify.identity.application.InvalidEmailChangeTokenException;
import fr.unify.identity.application.InvitationAlreadyAcceptedException;
import fr.unify.identity.application.InvitationValidationException;
import fr.unify.identity.application.PersonEmailAlreadyExistsException;
import fr.unify.identity.application.PersonNotFoundException;
import fr.unify.identity.application.PersonProfileAnonymizedException;
import fr.unify.identity.application.PersonProfileValidationException;
import fr.unify.identity.application.ProfileAlreadyAssignedException;
import fr.unify.identity.application.ProfileAssignedException;
import fr.unify.identity.application.ProfileImmutableException;
import fr.unify.identity.application.ProfileNotAssignedException;
import fr.unify.identity.application.ProfileNotFoundException;
import fr.unify.identity.application.ProfileUndeletableException;
import fr.unify.identity.application.ProfileValidationException;
import fr.unify.identity.application.SelfServiceProfileRequiredException;
import fr.unify.identity.application.ThemeDefaultException;
import fr.unify.identity.application.ThemeLabelAlreadyExistsException;
import fr.unify.identity.application.UserAccountAlreadyExistsForPersonException;
import fr.unify.identity.domain.EmailChangeRequestValidationException;
import fr.unify.shared.infrastructure.rest.ApiError;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/** Traduit les erreurs du contexte identité en codes stables et statuts HTTP. */
@RestControllerAdvice
public class IdentityExceptionHandler {

  public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  public static final String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";
  public static final String PERSON_NOT_FOUND = "PERSON_NOT_FOUND";
  public static final String ACCOUNT_ALREADY_EXISTS_FOR_PERSON =
      "ACCOUNT_ALREADY_EXISTS_FOR_PERSON";
  public static final String ACCOUNT_CONFLICT = "ACCOUNT_CONFLICT";
  public static final String INVITATION_ALREADY_ACCEPTED = "INVITATION_ALREADY_ACCEPTED";
  public static final String IDENTITY_PROVIDER_UNAVAILABLE = "IDENTITY_PROVIDER_UNAVAILABLE";
  public static final String PROFILE_ALREADY_ASSIGNED = "PROFILE_ALREADY_ASSIGNED";
  public static final String PROFILE_NOT_ASSIGNED = "PROFILE_NOT_ASSIGNED";
  public static final String PROFILE_NOT_FOUND = "PROFILE_NOT_FOUND";
  public static final String PROFILE_IMMUTABLE = "PROFILE_IMMUTABLE";
  public static final String PROFILE_UNDELETABLE = "PROFILE_UNDELETABLE";
  public static final String PROFILE_ASSIGNED = "PROFILE_ASSIGNED";
  public static final String SELF_SERVICE_PROFILE_REQUIRED = "SELF_SERVICE_PROFILE_REQUIRED";
  public static final String ACCOUNT_ALREADY_DISABLED = "ACCOUNT_ALREADY_DISABLED";
  public static final String ACCOUNT_ALREADY_ACTIVE = "ACCOUNT_ALREADY_ACTIVE";
  public static final String PERSON_ANONYMIZED = "PERSON_ANONYMIZED";
  public static final String PERSON_EMAIL_ALREADY_EXISTS = "PERSON_EMAIL_ALREADY_EXISTS";
  public static final String INVALID_EMAIL_CHANGE_TOKEN = "INVALID_EMAIL_CHANGE_TOKEN";
  public static final String THEME_LABEL_ALREADY_EXISTS = "THEME_LABEL_ALREADY_EXISTS";
  public static final String DESIGN_SYSTEM_THEME_NOT_FOUND = "DESIGN_SYSTEM_THEME_NOT_FOUND";
  public static final String THEME_DEFAULT = "THEME_DEFAULT";
  public static final String FONT_KEY_ALREADY_EXISTS = "FONT_KEY_ALREADY_EXISTS";
  public static final String FONT_LABEL_ALREADY_EXISTS = "FONT_LABEL_ALREADY_EXISTS";
  public static final String FONT_BUILT_IN = "FONT_BUILT_IN";
  public static final String FONT_IN_USE = "FONT_IN_USE";
  public static final String FONT_NOT_FOUND = "FONT_NOT_FOUND";
  public static final String DESIGN_SYSTEM_FONT_NOT_FOUND = "DESIGN_SYSTEM_FONT_NOT_FOUND";

  @ExceptionHandler(AccountNotFoundException.class)
  ResponseEntity<ApiError> handleNotFound(AccountNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(ACCOUNT_NOT_FOUND, "Compte utilisateur introuvable."));
  }

  @ExceptionHandler(PersonNotFoundException.class)
  ResponseEntity<ApiError> handlePersonNotFound(PersonNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(PERSON_NOT_FOUND, "Personne introuvable."));
  }

  @ExceptionHandler(InvitationValidationException.class)
  ResponseEntity<ApiError> handleValidation(InvitationValidationException exception) {
    return validationError(
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList());
  }

  @ExceptionHandler(UserAccountAlreadyExistsForPersonException.class)
  ResponseEntity<ApiError> handleAlreadyExists(
      UserAccountAlreadyExistsForPersonException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                ACCOUNT_ALREADY_EXISTS_FOR_PERSON,
                "Un Compte utilisateur existe déjà pour cette Personne."));
  }

  @ExceptionHandler(AccountSubjectConflictException.class)
  ResponseEntity<ApiError> handleSubjectConflict(AccountSubjectConflictException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(ACCOUNT_CONFLICT, "Ce compte est déjà lié à un autre Compte utilisateur."));
  }

  @ExceptionHandler(InvitationAlreadyAcceptedException.class)
  ResponseEntity<ApiError> handleAlreadyAccepted(InvitationAlreadyAcceptedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(INVITATION_ALREADY_ACCEPTED, "L'invitation a déjà été acceptée."));
  }

  @ExceptionHandler(IdentityProviderException.class)
  ResponseEntity<ApiError> handleIdentityProvider(IdentityProviderException exception) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ApiError.of(
                IDENTITY_PROVIDER_UNAVAILABLE,
                "Le fournisseur d'identité est indisponible ; la demande n'a pas pu être traitée."));
  }

  @ExceptionHandler(AccountValidationException.class)
  ResponseEntity<ApiError> handleAccountValidation(AccountValidationException exception) {
    return validationError(
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList());
  }

  @ExceptionHandler(ProfileNotFoundException.class)
  ResponseEntity<ApiError> handleProfileNotFound(ProfileNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(PROFILE_NOT_FOUND, "Profil introuvable."));
  }

  @ExceptionHandler(ProfileValidationException.class)
  ResponseEntity<ApiError> handleProfileValidation(ProfileValidationException exception) {
    return validationError(
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList());
  }

  @ExceptionHandler(ProfileImmutableException.class)
  ResponseEntity<ApiError> handleProfileImmutable(ProfileImmutableException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                PROFILE_IMMUTABLE,
                "Le Profil Administrateur est entièrement figé et ne peut pas être modifié."));
  }

  @ExceptionHandler(ProfileUndeletableException.class)
  ResponseEntity<ApiError> handleProfileUndeletable(ProfileUndeletableException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(PROFILE_UNDELETABLE, "Un Profil intégré ne peut pas être supprimé."));
  }

  @ExceptionHandler(ProfileAssignedException.class)
  ResponseEntity<ApiError> handleProfileAssigned(ProfileAssignedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                PROFILE_ASSIGNED,
                "Ce Profil est porté par "
                    + exception.accountCount()
                    + " Compte(s) utilisateur et ne peut pas être supprimé."));
  }

  @ExceptionHandler(ProfileAlreadyAssignedException.class)
  ResponseEntity<ApiError> handleProfileAlreadyAssigned(ProfileAlreadyAssignedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                PROFILE_ALREADY_ASSIGNED, "Ce Profil est déjà attribué au Compte utilisateur."));
  }

  @ExceptionHandler(ProfileNotAssignedException.class)
  ResponseEntity<ApiError> handleProfileNotAssigned(ProfileNotAssignedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                PROFILE_NOT_ASSIGNED, "Ce Profil n'est pas attribué au Compte utilisateur."));
  }

  @ExceptionHandler(SelfServiceProfileRequiredException.class)
  ResponseEntity<ApiError> handleSelfServiceProfileRequired(
      SelfServiceProfileRequiredException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                SELF_SERVICE_PROFILE_REQUIRED,
                "Le Profil « Élève / Adhérent » ne peut pas être retiré."));
  }

  @ExceptionHandler(AccountAlreadyDisabledException.class)
  ResponseEntity<ApiError> handleAccountAlreadyDisabled(AccountAlreadyDisabledException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(ACCOUNT_ALREADY_DISABLED, "Le Compte utilisateur est déjà désactivé."));
  }

  @ExceptionHandler(AccountAlreadyActiveException.class)
  ResponseEntity<ApiError> handleAccountAlreadyActive(AccountAlreadyActiveException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(ACCOUNT_ALREADY_ACTIVE, "Le Compte utilisateur est déjà actif."));
  }

  @ExceptionHandler(PersonProfileValidationException.class)
  ResponseEntity<ApiError> handlePersonProfileValidation(
      PersonProfileValidationException exception) {
    return validationError(
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList());
  }

  @ExceptionHandler(PersonProfileAnonymizedException.class)
  ResponseEntity<ApiError> handlePersonProfileAnonymized(
      PersonProfileAnonymizedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                PERSON_ANONYMIZED,
                "Cette Personne a été anonymisée et ne peut plus être modifiée."));
  }

  @ExceptionHandler(PersonEmailAlreadyExistsException.class)
  ResponseEntity<ApiError> handlePersonEmailAlreadyExists(
      PersonEmailAlreadyExistsException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                PERSON_EMAIL_ALREADY_EXISTS,
                "Une Personne ou une demande en attente utilise déjà cet e-mail."));
  }

  @ExceptionHandler(EmailChangeRequestValidationException.class)
  ResponseEntity<ApiError> handleEmailChangeValidation(
      EmailChangeRequestValidationException exception) {
    return validationError(
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList());
  }

  @ExceptionHandler(DesignSystemThemeValidationException.class)
  ResponseEntity<ApiError> handleDesignSystemThemeValidation(
      DesignSystemThemeValidationException exception) {
    return validationError(
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList());
  }

  private static ResponseEntity<ApiError> validationError(List<ApiError.FieldError> details) {
    return ResponseEntity.badRequest()
        .body(new ApiError(VALIDATION_ERROR, "La requête contient des champs invalides.", details));
  }

  @ExceptionHandler(DesignSystemFontValidationException.class)
  ResponseEntity<ApiError> handleDesignSystemFontValidation(
      DesignSystemFontValidationException exception) {
    return validationError(
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList());
  }

  @ExceptionHandler(FontKeyAlreadyExistsException.class)
  ResponseEntity<ApiError> handleFontKeyAlreadyExists(FontKeyAlreadyExistsException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                FONT_KEY_ALREADY_EXISTS, "Une police du catalogue utilise déjà cette clé."));
  }

  @ExceptionHandler(FontLabelAlreadyExistsException.class)
  ResponseEntity<ApiError> handleFontLabelAlreadyExists(FontLabelAlreadyExistsException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                FONT_LABEL_ALREADY_EXISTS, "Une police du catalogue utilise déjà ce libellé."));
  }

  @ExceptionHandler(FontNotFoundException.class)
  ResponseEntity<ApiError> handleFontNotFound(FontNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(FONT_NOT_FOUND, "Police du design system introuvable."));
  }

  @ExceptionHandler(FontBuiltInException.class)
  ResponseEntity<ApiError> handleFontBuiltIn(FontBuiltInException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                FONT_BUILT_IN, "Une police livrée avec l'application ne peut pas être supprimée."));
  }

  @ExceptionHandler(FontInUseException.class)
  ResponseEntity<ApiError> handleFontInUse(FontInUseException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                FONT_IN_USE,
                "Cette police est utilisée par au moins un thème et ne peut pas être supprimée."));
  }

  @ExceptionHandler(DesignSystemFontNotFoundException.class)
  ResponseEntity<ApiError> handleDesignSystemFontNotFound(
      DesignSystemFontNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(DESIGN_SYSTEM_FONT_NOT_FOUND, "Police du design system introuvable."));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ResponseEntity<ApiError> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException exception) {
    return validationError(List.of(new ApiError.FieldError("file", "FILE_TOO_LARGE")));
  }

  @ExceptionHandler(MultipartException.class)
  ResponseEntity<ApiError> handleMultipartException(MultipartException exception) {
    return validationError(
        List.of(
            new ApiError.FieldError("key", "REQUIRED"),
            new ApiError.FieldError("label", "REQUIRED"),
            new ApiError.FieldError("category", "REQUIRED"),
            new ApiError.FieldError("file", "REQUIRED")));
  }

  @ExceptionHandler(ThemeLabelAlreadyExistsException.class)
  ResponseEntity<ApiError> handleThemeLabelAlreadyExists(
      ThemeLabelAlreadyExistsException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                THEME_LABEL_ALREADY_EXISTS, "Un thème du catalogue utilise déjà ce libellé."));
  }

  @ExceptionHandler(DesignSystemThemeNotFoundException.class)
  ResponseEntity<ApiError> handleDesignSystemThemeNotFound(
      DesignSystemThemeNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(DESIGN_SYSTEM_THEME_NOT_FOUND, "Thème du design system introuvable."));
  }

  @ExceptionHandler(ThemeDefaultException.class)
  ResponseEntity<ApiError> handleThemeDefault(ThemeDefaultException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(THEME_DEFAULT, "Le thème par défaut ne peut pas être supprimé."));
  }

  @ExceptionHandler(InvalidEmailChangeTokenException.class)
  ResponseEntity<ApiError> handleInvalidEmailChangeToken(
      InvalidEmailChangeTokenException exception) {
    return ResponseEntity.badRequest()
        .body(
            ApiError.of(
                INVALID_EMAIL_CHANGE_TOKEN,
                "Le lien de confirmation est invalide, expiré ou déjà utilisé."));
  }
}
