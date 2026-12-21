import {
  UserManager,
  WebStorageStateStore,
  type User,
  type UserManagerSettings,
} from 'oidc-client-ts';
import { CALLBACK_PATH, oidcConfig, type OidcConfig } from './oidcConfig';

export interface AuthenticatedUser {
  email: string;
  name: string;
  accessToken: string;
  expiresAt: number | null;
}

export interface AuthClient {
  isCallbackUrl: () => boolean;
  getCurrentUser: () => Promise<AuthenticatedUser | null>;
  login: () => Promise<void>;
  completeLogin: () => Promise<AuthenticatedUser>;
  logout: () => Promise<void>;
}

export interface UserManagerLike {
  getUser: () => Promise<User | null>;
  signinRedirect: () => Promise<void>;
  signinRedirectCallback: () => Promise<User>;
  signinSilent: () => Promise<User | null>;
  removeUser: () => Promise<void>;
  signoutRedirect: () => Promise<void>;
}

export function buildUserManagerSettings(config: OidcConfig): UserManagerSettings {
  return {
    authority: config.issuer,
    client_id: config.clientId,
    redirect_uri: config.redirectUri,
    post_logout_redirect_uri: config.postLogoutRedirectUri,
    // Flux Authorization Code (PKCE S256 appliqué par oidc-client-ts, aucun secret client).
    response_type: 'code',
    scope: config.scope,
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
    stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
    automaticSilentRenew: false,
    monitorSession: false,
  };
}

export function createUserManager(config: OidcConfig = oidcConfig): UserManager {
  return new UserManager(buildUserManagerSettings(config));
}

function toAuthenticatedUser(user: User): AuthenticatedUser {
  const profile = user.profile;
  const email =
    typeof profile.email === 'string'
      ? profile.email
      : (profile.preferred_username ?? user.profile.sub);
  const name = typeof profile.name === 'string' && profile.name.length > 0 ? profile.name : email;
  const expiresAt = typeof user.expires_at === 'number' ? user.expires_at * 1000 : null;
  return { email, name, accessToken: user.access_token, expiresAt };
}

export class OidcAuthClient implements AuthClient {
  constructor(
    private readonly manager: UserManagerLike = createUserManager(),
    private readonly pathname: () => string = () => window.location.pathname,
  ) {}

  isCallbackUrl(): boolean {
    return this.pathname() === CALLBACK_PATH;
  }

  async getCurrentUser(): Promise<AuthenticatedUser | null> {
    const user = await this.manager.getUser();
    if (user === null) {
      return null;
    }
    if (!user.expired) {
      return toAuthenticatedUser(user);
    }
    try {
      const renewed = await this.manager.signinSilent();
      return renewed === null ? null : toAuthenticatedUser(renewed);
    } catch {
      await this.manager.removeUser();
      return null;
    }
  }

  async login(): Promise<void> {
    await this.manager.signinRedirect();
  }

  async completeLogin(): Promise<AuthenticatedUser> {
    const user = await this.manager.signinRedirectCallback();
    return toAuthenticatedUser(user);
  }

  async logout(): Promise<void> {
    try {
      await this.manager.signoutRedirect();
    } finally {
      await this.manager.removeUser();
    }
  }
}

export const oidcAuthClient: AuthClient = new OidcAuthClient();
