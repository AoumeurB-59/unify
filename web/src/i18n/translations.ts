export type Language = 'fr' | 'ar';

export const LANGUAGES: readonly Language[] = ['fr', 'ar'];

export const LANGUAGE_STORAGE_KEY = 'unify.language';

export const LANGUAGE_LABELS: Record<Language, string> = {
  fr: 'Français',
  ar: 'العربية',
};

const french = {
  'app.tagline': 'Gestion associative — espace sécurisé.',
  'a11y.skipToContent': 'Aller au contenu principal',
  'auth.loading': 'Chargement…',
  'auth.login': 'Se connecter',
  'auth.logout': 'Se déconnecter',
  'auth.loginError': 'La connexion a échoué. Veuillez réessayer.',
  'auth.loginStartError': 'Impossible de démarrer la connexion.',
  'auth.logoutError': 'Impossible de se déconnecter.',
  'auth.sessionExpired': 'Votre session a expiré. Veuillez vous reconnecter.',
  'nav.main': 'Navigation principale',
  'nav.dashboard': 'Tableau de bord',
  'nav.profile': 'Profil',
  'dashboard.title': 'Tableau de bord',
  'dashboard.loading': 'Chargement de votre espace…',
  'dashboard.greeting': 'Bonjour {name}',
  'dashboard.subtitle': 'Voici votre espace personnel.',
  'dashboard.todayLabel': 'Date du jour',
  'dashboard.parisTimeLabel': 'Heure de Paris',
  'dashboard.profilesTitle': 'Profils attribués',
  'dashboard.spacesTitle': 'Vos espaces',
  'dashboard.noSpaces': 'Aucun espace n’est attribué à votre Compte utilisateur.',
  'dashboard.adminTitle': 'Administration',
  'dashboard.adminDescription':
    'Gérez les Personnes, les comptes utilisateur, la matrice des permissions et le journal d’audit.',
  'dashboard.staffTitle': 'Suivi administratif',
  'dashboard.staffDescription':
    'Accédez au suivi des adhérents, des inscriptions et des dossiers administratifs.',
  'dashboard.teacherTitle': 'Espace Intervenant',
  'dashboard.teacherDescription': 'Préparez vos activités, vos séances et le suivi pédagogique.',
  'dashboard.memberTitle': 'Espace Élève / Adhérent',
  'dashboard.memberDescription':
    'Gérez votre inscription, vos informations et vos démarches personnelles.',
  'dashboard.parentTitle': 'Espace Parent / Responsable légal',
  'dashboard.parentDescription':
    'Suivez les inscriptions et la scolarité de vos enfants rattachés.',
  'profile.title': 'Mon profil',
  'profile.loadError': 'Impossible de charger votre profil.',
  'profile.accountInactive':
    'Votre Compte utilisateur est désactivé ou introuvable. Contactez un administrateur.',
  'profile.retry': 'Réessayer',
  'profile.identityTitle': 'Identité',
  'profile.lastName': 'Nom',
  'profile.firstName': 'Prénom',
  'profile.birthDate': 'Date de naissance',
  'profile.email': 'E-mail',
  'profile.profilesTitle': 'Profils attribués',
  'profile.regionalTitle': 'Formats régionaux',
  'profile.regionalHint':
    'Les formats régionaux restent français quelle que soit la langue choisie.',
  'profile.regionalDate': 'Date',
  'profile.regionalTime': 'Heure (24 h)',
  'profile.regionalCurrency': 'Exemple de montant (EUR)',
  'profile.regionalTimeZone': 'Fuseau horaire',
  'profile.ADMINISTRATEUR': 'Administrateur',
  'profile.PERSONNEL_ADMINISTRATIF': 'Personnel administratif',
  'profile.INTERVENANT': 'Intervenant',
  'profile.ELEVE_ADHERENT': 'Élève / Adhérent',
  'profile.PARENT_RESPONSABLE_LEGAL': 'Parent / Responsable légal',
  'settings.language': 'Langue',
  'settings.themeToLight': 'Passer au thème clair',
  'settings.themeToDark': 'Passer au thème sombre',
  'settings.themeFollowSystem': 'Suivre le système',
} as const;

export type TranslationKey = keyof typeof french;

export type TranslationParams = Record<string, string | number>;

const arabic: Record<TranslationKey, string> = {
  'app.tagline': 'إدارة الجمعية — مساحة آمنة.',
  'a11y.skipToContent': 'الانتقال إلى المحتوى الرئيسي',
  'auth.loading': 'جارٍ التحميل…',
  'auth.login': 'تسجيل الدخول',
  'auth.logout': 'تسجيل الخروج',
  'auth.loginError': 'فشل تسجيل الدخول. يرجى المحاولة مرة أخرى.',
  'auth.loginStartError': 'تعذّر بدء عملية تسجيل الدخول.',
  'auth.logoutError': 'تعذّر تسجيل الخروج.',
  'auth.sessionExpired': 'انتهت صلاحية جلستك. يرجى تسجيل الدخول مجددًا.',
  'nav.main': 'التنقل الرئيسي',
  'nav.dashboard': 'لوحة التحكم',
  'nav.profile': 'الملف الشخصي',
  'dashboard.title': 'لوحة التحكم',
  'dashboard.loading': 'جارٍ تحميل مساحتك…',
  'dashboard.greeting': 'مرحبًا {name}',
  'dashboard.subtitle': 'هذه مساحتك الشخصية.',
  'dashboard.todayLabel': 'تاريخ اليوم',
  'dashboard.parisTimeLabel': 'توقيت باريس',
  'dashboard.profilesTitle': 'الملفات الشخصية الممنوحة',
  'dashboard.spacesTitle': 'مساحاتك',
  'dashboard.noSpaces': 'لا توجد مساحات ممنوحة لحساب المستخدم الخاص بك.',
  'dashboard.adminTitle': 'الإدارة',
  'dashboard.adminDescription': 'أدر الأشخاص وحسابات المستخدمين ومصفوفة الصلاحيات وسجل التدقيق.',
  'dashboard.staffTitle': 'المتابعة الإدارية',
  'dashboard.staffDescription': 'تابع المنتسبين والتسجيلات والملفات الإدارية.',
  'dashboard.teacherTitle': 'مساحة المتدخل',
  'dashboard.teacherDescription': 'حضّر أنشطتك وحصصك والمتابعة التربوية.',
  'dashboard.memberTitle': 'مساحة التلميذ / المنخرط',
  'dashboard.memberDescription': 'أدر تسجيلك ومعلوماتك وإجراءاتك الشخصية.',
  'dashboard.parentTitle': 'مساحة ولي الأمر / المسؤول القانوني',
  'dashboard.parentDescription': 'تابع تسجيلات أبنائك ومستواهم الدراسي.',
  'profile.title': 'ملفي الشخصي',
  'profile.loadError': 'تعذّر تحميل ملفك الشخصي.',
  'profile.accountInactive': 'حساب المستخدم الخاص بك معطّل أو غير موجود. يرجى التواصل مع المسؤول.',
  'profile.retry': 'إعادة المحاولة',
  'profile.identityTitle': 'الهوية',
  'profile.lastName': 'اللقب',
  'profile.firstName': 'الاسم الشخصي',
  'profile.birthDate': 'تاريخ الميلاد',
  'profile.email': 'البريد الإلكتروني',
  'profile.profilesTitle': 'الملفات الشخصية الممنوحة',
  'profile.regionalTitle': 'التنسيقات الإقليمية',
  'profile.regionalHint': 'تبقى التنسيقات الإقليمية فرنسية مهما كانت اللغة المختارة.',
  'profile.regionalDate': 'التاريخ',
  'profile.regionalTime': 'الوقت (24 ساعة)',
  'profile.regionalCurrency': 'مثال مبلغ (EUR)',
  'profile.regionalTimeZone': 'المنطقة الزمنية',
  'profile.ADMINISTRATEUR': 'مسؤول',
  'profile.PERSONNEL_ADMINISTRATIF': 'الطاقم الإداري',
  'profile.INTERVENANT': 'متدخل',
  'profile.ELEVE_ADHERENT': 'تلميذ / منخرط',
  'profile.PARENT_RESPONSABLE_LEGAL': 'ولي الأمر / المسؤول القانوني',
  'settings.language': 'اللغة',
  'settings.themeToLight': 'التبديل إلى المظهر الفاتح',
  'settings.themeToDark': 'التبديل إلى المظهر الداكن',
  'settings.themeFollowSystem': 'اتّباع إعداد النظام',
};

export const TRANSLATIONS: Record<Language, Record<TranslationKey, string>> = {
  fr: french,
  ar: arabic,
};

export function translate(
  language: Language,
  key: TranslationKey,
  params?: TranslationParams,
): string {
  const template = TRANSLATIONS[language][key];
  if (params === undefined) {
    return template;
  }
  return template.replace(/\{(\w+)\}/g, (match, name: string) => {
    const value = params[name];
    return value === undefined ? match : String(value);
  });
}

export function isRtl(language: Language): boolean {
  return language === 'ar';
}
