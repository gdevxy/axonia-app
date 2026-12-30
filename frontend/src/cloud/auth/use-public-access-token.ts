import { useAuth } from "@/auth/session";
import { setAccessToken } from "@/auth/token";

/**
 * Publishes the bearer a public route's requests ride on. Public routes render outside AuthGuard,
 * so each one publishes the token itself; an authenticated visitor's join or accept then carries
 * their identity, and an anonymous one publishes nothing.
 */
export function usePublicAccessToken(): void {
  const auth = useAuth();
  setAccessToken(auth.user?.access_token);
}
