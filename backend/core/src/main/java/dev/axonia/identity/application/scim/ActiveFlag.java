package dev.axonia.identity.application.scim;

import java.util.Locale;

import lombok.experimental.UtilityClass;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** How a directory writes {@code active}: a boolean, or its name in any case, as Entra sends it. */
@UtilityClass
class ActiveFlag {

    /** Null where the directory says nothing (RFC 7644 3.5.2). */
    Boolean read(Object value) {

        return switch (value) {
            case null -> null;
            case Boolean flag -> flag;
            case String name -> named(name);
            default -> throw unreadable();
        };
    }

    private Boolean named(String name) {

        return switch (name.toLowerCase(Locale.ROOT)) {
            case "true" -> true;
            case "false" -> false;
            default -> throw unreadable();
        };
    }

    private ScimException unreadable() {

        return ScimException.invalidValue("active is true or false.");
    }

    static final class Deserializer extends ValueDeserializer<Boolean> {

        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) {

            return read(context.readValue(parser, Object.class));
        }
    }
}
