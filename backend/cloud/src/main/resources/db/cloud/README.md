Migrations only the Cloud edition runs, in the one version sequence of `core`'s `db/migration` and the Self-hosted edition's `db/selfhosted`.
A change to anything the open core owns belongs in `db/migration`; `SchemaParityTest` fails otherwise.
This file also keeps the folder in the built jar while it holds no migration, and a missing folder refuses the start.
