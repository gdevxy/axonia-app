package dev.axonia.support.application.port.out;

import dev.axonia.support.application.ReportContext;
import dev.axonia.support.application.ReportSubmission;

/**
 * The assembler's seam. {@link ReportSubmission}'s own decisions - validation, the budget, the order of persist and
 * dispatch - have nothing to do with how the caller was identified, so they are tested against this rather than against
 * a class that reads the security context.
 */
public interface ReportContextSource {

    ReportContext assemble(String page, String browser);
}
