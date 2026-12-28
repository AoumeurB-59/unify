package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.DeleteDesignSystemFontUseCase;
import fr.unify.identity.application.DesignSystemFontFieldError;
import fr.unify.identity.application.DesignSystemFontUpload;
import fr.unify.identity.application.DesignSystemFontValidationException;
import fr.unify.identity.application.DesignSystemFontView;
import fr.unify.identity.application.GetDesignSystemFontFileUseCase;
import fr.unify.identity.application.ImportDesignSystemFontUseCase;
import fr.unify.identity.application.ListDesignSystemFontsUseCase;
import fr.unify.identity.domain.DesignSystemFont;
import fr.unify.identity.domain.DesignSystemFontFile;
import fr.unify.shared.infrastructure.rest.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

@Tag(
    name = "Design system",
    description = "Catalogue public et administration des polices du design system.")
@RestController
@RequestMapping("/api/v1/design-system/fonts")
public class DesignSystemFontController {

  public static final MediaType FONT_WOFF2 = MediaType.parseMediaType("font/woff2");
  static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

  private final ListDesignSystemFontsUseCase listFonts;
  private final ImportDesignSystemFontUseCase importFont;
  private final DeleteDesignSystemFontUseCase deleteFont;
  private final GetDesignSystemFontFileUseCase getFontFile;

  public DesignSystemFontController(
      ListDesignSystemFontsUseCase listFonts,
      ImportDesignSystemFontUseCase importFont,
      DeleteDesignSystemFontUseCase deleteFont,
      GetDesignSystemFontFileUseCase getFontFile) {
    this.listFonts = Objects.requireNonNull(listFonts, "listFonts");
    this.importFont = Objects.requireNonNull(importFont, "importFont");
    this.deleteFont = Objects.requireNonNull(deleteFont, "deleteFont");
    this.getFontFile = Objects.requireNonNull(getFontFile, "getFontFile");
  }

  @Operation(
      operationId = "listDesignSystemFonts",
      summary = "Consulter la liste d'administration des polices du design system",
      description =
          "Retourne les polices livrées puis importées avec leurs métadonnées. Exige la permission"
              + " `identity/design-system/READ`.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Liste d'administration des polices du design system",
        content =
            @Content(
                array =
                    @ArraySchema(
                        schema = @Schema(implementation = DesignSystemFontResponse.class)))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton d'accès absent ou invalide (`UNAUTHENTICATED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/design-system/READ` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping
  public List<DesignSystemFontResponse> listFonts() {
    return listFonts.listForAdministration().stream().map(DesignSystemFontResponse::from).toList();
  }

  @Operation(
      operationId = "importDesignSystemFont",
      summary = "Importer une police .woff2 du design system",
      description =
          "Importe une police variable .woff2 (`key`, `label`, `category`, `file`) de 2 Mio"
              + " maximum, vérifie sa signature binaire `wOF2`, calcule son SHA-256 et sa taille,"
              + " puis trace l'import dans le journal d'audit. Exige la permission"
              + " `identity/design-system/UPDATE`, vérifiée avant tout contrôle de format.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Police importée",
        content = @Content(schema = @Schema(implementation = DesignSystemFontResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description =
            "Requête invalide (`VALIDATION_ERROR` : `REQUIRED`, `TOO_LONG`, `INVALID_FONT_KEY`,"
                + " `INVALID_CATEGORY`, `INVALID_FONT_FILE`, `FILE_TOO_LARGE`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton d'accès absent ou invalide (`UNAUTHENTICATED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/design-system/UPDATE` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Clé déjà utilisée (`FONT_KEY_ALREADY_EXISTS`) ou libellé déjà utilisé"
                + " (`FONT_LABEL_ALREADY_EXISTS`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public DesignSystemFontResponse importFont(HttpServletRequest request) {
    importFont.requireImportPermission();
    DesignSystemFont font = importFont.importFont(readUpload(request));
    return DesignSystemFontResponse.from(DesignSystemFontView.fromImported(font));
  }

  @Operation(
      operationId = "getDesignSystemFontFile",
      summary = "Télécharger le fichier .woff2 d'une police importée du design system",
      description =
          "Endpoint public, sans authentification : sert le fichier .woff2 d'une police importée"
              + " avec un type MIME `font/woff2`, un cache long et immuable et un ETag. Une clé"
              + " inconnue ou celle d'une police livrée renvoie 404"
              + " (`DESIGN_SYSTEM_FONT_NOT_FOUND`).")
  @SecurityRequirements
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Fichier .woff2 de la police importée",
        content = @Content(mediaType = "font/woff2")),
    @ApiResponse(
        responseCode = "404",
        description = "Police inconnue ou livrée (`DESIGN_SYSTEM_FONT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @GetMapping("/{key}/file")
  public ResponseEntity<byte[]> getFontFile(
      @Parameter(description = "Clé stable de la police.") @PathVariable String key) {
    DesignSystemFontFile file = getFontFile.getFile(key);
    String filename = file.font().key() + ".woff2";
    return ResponseEntity.ok()
        .contentType(FONT_WOFF2)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline().filename(filename).build().toString())
        .header("X-Content-Type-Options", "nosniff")
        .header(HttpHeaders.ETAG, "\"" + file.font().sha256() + "\"")
        .header(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL)
        .body(file.content());
  }

  @Operation(
      operationId = "deleteDesignSystemFont",
      summary = "Supprimer une police importée du design system",
      description =
          "Supprime une police importée non référencée par un thème et trace la suppression dans"
              + " le journal d'audit (`DESIGN_SYSTEM_FONT_DELETED` avec `fontKey`, `label` et"
              + " `category`). Une police livrée est refusée (`FONT_BUILT_IN`) et une police"
              + " référencée par au moins un thème est refusée (`FONT_IN_USE`). Exige la permission"
              + " `identity/design-system/UPDATE`.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Police supprimée"),
    @ApiResponse(
        responseCode = "401",
        description = "Jeton d'accès absent ou invalide (`UNAUTHENTICATED`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "Permission `identity/design-system/UPDATE` absente, Compte utilisateur absent ou"
                + " désactivé (`ACCESS_DENIED`).",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Police inconnue (`FONT_NOT_FOUND`)",
        content = @Content(schema = @Schema(implementation = ApiError.class))),
    @ApiResponse(
        responseCode = "409",
        description =
            "Police livrée (`FONT_BUILT_IN`) ou police référencée par un thème (`FONT_IN_USE`)"
                + " non supprimable",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
  })
  @DeleteMapping("/{key}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteFont(
      @Parameter(description = "Clé stable de la police.") @PathVariable String key) {
    deleteFont.deleteFont(key);
  }

  private static DesignSystemFontUpload readUpload(HttpServletRequest request) {
    if (!(request instanceof MultipartHttpServletRequest multipart)) {
      return emptyUpload();
    }
    try {
      return extractUpload(multipart);
    } catch (MultipartException exception) {
      throw exception;
    } catch (RuntimeException exception) {
      throw malformedMultipartException(exception);
    }
  }

  private static DesignSystemFontUpload extractUpload(MultipartHttpServletRequest multipart) {
    String key = multipart.getParameter("key");
    String label = multipart.getParameter("label");
    String category = multipart.getParameter("category");
    byte[] content = readFileContent(multipart);
    return new DesignSystemFontUpload(key, label, category, content);
  }

  private static DesignSystemFontUpload emptyUpload() {
    return new DesignSystemFontUpload(null, null, null, null);
  }

  private static DesignSystemFontValidationException malformedMultipartException(
      RuntimeException exception) {
    if (isSizeLimitExceeded(exception)) {
      return new DesignSystemFontValidationException(
          List.of(
              new DesignSystemFontFieldError(
                  DesignSystemFontFieldError.FILE, DesignSystemFontFieldError.FILE_TOO_LARGE)));
    }
    return new DesignSystemFontValidationException(
        List.of(
            new DesignSystemFontFieldError(
                DesignSystemFontFieldError.KEY, DesignSystemFontFieldError.REQUIRED),
            new DesignSystemFontFieldError(
                DesignSystemFontFieldError.LABEL, DesignSystemFontFieldError.REQUIRED),
            new DesignSystemFontFieldError(
                DesignSystemFontFieldError.CATEGORY, DesignSystemFontFieldError.REQUIRED),
            new DesignSystemFontFieldError(
                DesignSystemFontFieldError.FILE, DesignSystemFontFieldError.REQUIRED)));
  }

  private static boolean isSizeLimitExceeded(Throwable exception) {
    Throwable current = exception;
    while (current != null) {
      String name = current.getClass().getSimpleName();
      String message = current.getMessage();
      if (name.contains("SizeLimitExceeded")
          || name.contains("SizeException")
          || (message != null && message.toLowerCase(Locale.ROOT).contains("size"))) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  private static byte[] readFileContent(MultipartHttpServletRequest multipart) {
    if (!multipart.getFileMap().containsKey("file")) {
      return null;
    }
    MultipartFile file = multipart.getFile("file");
    if (file == null) {
      return null;
    }
    try {
      return file.getBytes();
    } catch (IOException exception) {
      return new byte[0];
    }
  }
}
