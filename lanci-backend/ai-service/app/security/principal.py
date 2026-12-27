"""Who is calling. The token is checked here (signature, issuer, audience, expiry) and permissions are
checked per endpoint: the service never trusts the proxy or the browser (architecture v1.3, 4.4)."""
from dataclasses import dataclass
from uuid import UUID

import jwt

from app.core.errors import ApiError
from app.security.jwks import KeyStore


@dataclass(frozen=True)
class Principal:
    user_id: UUID
    roles: frozenset[str]
    perms: frozenset[str]
    token: str

    @property
    def is_student(self) -> bool:
        return "STUDENT" in self.roles

    def require(self, permission: str) -> None:
        if permission not in self.perms:
            raise ApiError(403, "FORBIDDEN", "You are not allowed to do this.")


class Authenticator:
    def __init__(self, keys: KeyStore, issuer: str, audience: str):
        self._keys, self._issuer, self._audience = keys, issuer, audience

    async def authenticate(self, header: str | None) -> Principal:
        scheme, _, token = (header or "").partition(" ")
        if scheme.lower() != "bearer" or not token:
            raise ApiError(401, "UNAUTHORIZED", "Sign in to continue.")
        try:
            key = await self._keys.key(jwt.get_unverified_header(token).get("kid"))
            if key is None:
                raise jwt.InvalidTokenError("unknown key")
            claims = jwt.decode(token, key, algorithms=["RS256"], issuer=self._issuer, audience=self._audience,
                                leeway=30, options={"require": ["exp", "iat", "sub"]})
            if "use" in claims:  # enrolment and other single-purpose tokens are not sessions
                raise jwt.InvalidTokenError("single-purpose token")
            return Principal(UUID(claims["sub"]), frozenset(claims.get("roles", [])),
                             frozenset(claims.get("perms", [])), token)
        except (jwt.InvalidTokenError, ValueError) as error:
            raise ApiError(401, "UNAUTHORIZED", "Sign in to continue.") from error
