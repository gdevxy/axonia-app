package dev.axonia;

import org.springframework.test.context.ContextConfiguration;

/** The Cloud schema's own foreign keys, once it and the open schema differ, on {@link AxoniaApplication}. */
@ContextConfiguration(classes = AxoniaApplication.class, inheritLocations = false)
class CloudForeignKeyIndexGuardTest extends ForeignKeyIndexGuardTest {
}
