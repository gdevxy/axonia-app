package dev.axonia.broker.adapter.out.dns;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;

import org.springframework.stereotype.Component;

import dev.axonia.broker.application.EmailDomainClaims;
import dev.axonia.broker.application.port.out.TxtRecords;
import lombok.extern.slf4j.Slf4j;

/**
 * Reads TXT records through the JDK's own DNS provider, so domain-ownership verification needs no resolver library.
 *
 * <p>
 * The name being looked up is composed from a domain a tenant typed, which makes this outbound I/O against an
 * attacker-influenced target: a tenant could claim a domain whose nameserver simply never answers. Both JNDI DNS
 * timeouts are therefore set explicitly rather than left at their defaults - one round of at most
 * {@value #LOOKUP_TIMEOUT_MILLIS} ms per configured nameserver instead of the default four doubling rounds - so a
 * verification attempt cannot park a request thread. The domain itself is validated against a hostname pattern by
 * {@link EmailDomainClaims} before it ever reaches this class, so the composed name carries nothing a JNDI URL could be
 * built out of.
 *
 * <p>
 * Every {@link NamingException} answers with an empty list. A name that does not resolve, a domain publishing no TXT
 * record and a nameserver that timed out are all "not proved yet" to the caller, and none of them is a fault the
 * administrator waiting on the answer can act on differently.
 */
@Slf4j
@Component
class DnsTxtRecords implements TxtRecords {

    /** Milliseconds allowed for one query to one nameserver. */
    static final String LOOKUP_TIMEOUT_MILLIS = "2000";

    /** One round over the configured nameservers, rather than JNDI's default four with a doubling timeout. */
    static final String LOOKUP_ROUNDS = "1";

    private static final String[] TXT_ATTRIBUTE = {"TXT"};

    @Override
    public List<String> txtRecordsOf(String name) {

        DirContext context = null;
        try {
            context = directoryContext();
            return valuesOf(context.getAttributes(name, TXT_ATTRIBUTE).get("TXT"));
        } catch (NamingException ex) {
            log.debug("No TXT records readable at {}", name, ex);
            return List.of();
        } finally {
            closeQuietly(context);
        }
    }

    /** The DNS-backed JNDI context, and the seam the adapter's own tests substitute a stub through. */
    DirContext directoryContext() throws NamingException {

        return new InitialDirContext(environment());
    }

    /** The JNDI environment, including both timeout knobs. Package-private so a test can assert they are set. */
    static Hashtable<String, String> environment() {

        var environment = new Hashtable<String, String>();
        environment.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
        environment.put(Context.PROVIDER_URL, "dns:");
        environment.put("com.sun.jndi.dns.timeout.initial", LOOKUP_TIMEOUT_MILLIS);
        environment.put("com.sun.jndi.dns.timeout.retries", LOOKUP_ROUNDS);
        return environment;
    }

    /**
     * The strings behind one TXT attribute, one per published record. The JDK provider hands a record back quoted, so
     * the quotes come off before anything compares the value to a token.
     */
    private static List<String> valuesOf(Attribute attribute) throws NamingException {

        if (attribute == null) {
            return List.of();
        }
        var values = new ArrayList<String>(attribute.size());
        for (var i = 0; i < attribute.size(); i++) {
            values.add(unquote(String.valueOf(attribute.get(i))));
        }
        return values;
    }

    private static String unquote(String value) {

        return value.replace("\"", "");
    }

    private static void closeQuietly(DirContext context) {

        if (context == null) {
            return;
        }
        try {
            context.close();
        } catch (NamingException ex) {
            log.debug("Closing the DNS context failed", ex);
        }
    }
}
