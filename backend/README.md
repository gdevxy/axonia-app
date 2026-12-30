# Dev

Resetting the dev environment can be done by running the following command:

```bash
docker compose -f backend/compose.yaml down
docker volume rm backend_postgres_data
```

Build the Keycloak linking extension **before** bringing the stack up.
`compose.yaml` bind-mounts `keycloak/extension/target/axonia-keycloak-linking.jar`, and Docker creates a *directory* at that path when the jar is absent, which Keycloak loads as nothing at all.
The stack then comes up green running a pre-0074 Keycloak with no `axonia-sibling-link` provider and no error anywhere to say so.

```bash
cd backend/keycloak/extension && mvn package
```

Start the application

```bash
(cd backend && ./mvnw -pl cloud -am -DskipTests spring-boot:run -Dspring-boot.run.profiles=DEV)
```

Then, once it and Keycloak are both up:

```bash
backend/keycloak/seed-org-memberships.sh
backend/keycloak/seed-scim-org-units.sh
KC_BASE_URL=http://localhost:8081 backend/keycloak/configure-first-broker-login.sh axonia-dev
```

The last one installs the `axonia first broker login` flow and binds it at realm level, which is what makes the extension actually run.
The realm import cannot do it: registering the authenticator depends on the jar being on the server's provider path, which is a property of the image and not of any realm.
See [[keycloak/README.md]] for the full picture.

The Self-hosted edition's DEV run starts its database, a stand-in identity provider and a mail catcher from `deploy/dev/compose.yaml`.
Its steps are in [[../deploy/dev/README.md]].
