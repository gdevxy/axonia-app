package dev.axonia;

/** One thing the catalogue says about one object: the table it belongs to, its name, the role it names, its text. */
record SchemaFact(String owner, String name, String role, String definition) {
}
