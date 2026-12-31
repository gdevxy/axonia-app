package dev.axonia.identity.adapter.out.request;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import dev.axonia.identity.api.spi.ArrivingAddresses;
import dev.axonia.identity.application.port.out.VouchedAddresses;
import lombok.RequiredArgsConstructor;

/** Keeps the answer in the request's attributes, with whom it is about, so no other caller can be given it. */
@Component
@RequiredArgsConstructor
class VouchedAddressesOfRequest implements VouchedAddresses {

    private static final String ANSWER = VouchedAddressesOfRequest.class.getName() + ".answer";

    private final List<ArrivingAddresses> sources;

    @Override
    public List<String> of(String organizationId, String subject) {

        var request = RequestContextHolder.getRequestAttributes();
        if (request == null) {
            return ask(organizationId, subject);
        }
        if (request.getAttribute(ANSWER, RequestAttributes.SCOPE_REQUEST) instanceof Answer answer
                && answer.isAbout(organizationId, subject)) {
            return answer.addresses();
        }
        var addresses = ask(organizationId, subject);
        request.setAttribute(ANSWER, new Answer(organizationId, subject, addresses), RequestAttributes.SCOPE_REQUEST);
        return addresses;
    }

    private List<String> ask(String organizationId, String subject) {

        return sources.stream().flatMap(source -> source.of(organizationId, subject).stream()).distinct().toList();
    }

    private record Answer(String organizationId, String subject, List<String> addresses) {

        boolean isAbout(String organizationId, String subject) {

            return this.organizationId.equals(organizationId) && this.subject.equals(subject);
        }
    }
}
