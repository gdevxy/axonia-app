/**
 * The support bounded context: an in-product channel a signed-in member reaches from anywhere to report something
 * broken or suggest something. Owns the report's model, the quotable {@link dev.axonia.support.domain.ReportReference}
 * it hands back, and the receipt proving one was filed. Delivery is a mail to a per-category intake address that
 * Cloudflare forwards into a parser which creates the tracked issue, so this context knows nothing about issues.
 *
 * <p>
 * It deliberately holds no report prose: the transport owns delivery once it accepts a message, so there is no retry to
 * hold a body for, and a free-text column authored by one member and capable of naming others would be personal data
 * stored to serve a retry that never runs.
 */
@ApplicationModule(displayName = "Support")
package dev.axonia.support;

import org.springframework.modulith.ApplicationModule;
