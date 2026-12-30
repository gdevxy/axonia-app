package dev.axonia.broker.adapter.out.dns;

import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.abort;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DnsTxtRecordsTest {

    private static final String NAME = "_axonia-verification.acme.example";

    @Test
    void readsEveryTxtValueAndStripsTheResolversQuotes() throws NamingException {

        // given - a real zone carries other TXT records beside the proof
        var txt = new BasicAttribute("TXT");
        txt.add("\"axonia-domain-verification=abc\"");
        txt.add("\"v=spf1 -all\"");
        var context = contextReturning(txt);

        // when
        var actual = adapterOver(context).txtRecordsOf(NAME);

        // then
        assertThat(actual).containsExactly("axonia-domain-verification=abc", "v=spf1 -all");
        verify(context).close();
    }

    @Test
    void aNameWithNoTxtRecordReadsAsNoProof() throws NamingException {

        // given
        var context = mock(DirContext.class);
        when(context.getAttributes(eq(NAME), any(String[].class))).thenReturn(new BasicAttributes());

        // then
        assertThat(adapterOver(context).txtRecordsOf(NAME)).isEmpty();
    }

    @Test
    void anUnreachableNameReadsAsNoProof() {

        // given - a domain nobody resolves, and a nameserver that timed out, are both simply "not proved yet"
        var adapter = new DnsTxtRecords() {
            @Override
            DirContext directoryContext() throws NamingException {
                throw new NameNotFoundException(NAME);
            }
        };

        // then
        assertThat(adapter.txtRecordsOf(NAME)).isEmpty();
    }

    @Test
    void aContextThatWillNotCloseDoesNotFailTheLookup() throws NamingException {

        // given
        var context = contextReturning(new BasicAttribute("TXT", "\"axonia-domain-verification=abc\""));
        doThrow(new NamingException("connection already gone")).when(context).close();

        // then
        assertThat(adapterOver(context).txtRecordsOf(NAME)).containsExactly("axonia-domain-verification=abc");
    }

    @Test
    void bothLookupTimeoutsAreSetSoAnUnansweringNameserverCannotParkTheThread() {

        var environment = DnsTxtRecords.environment();

        assertThat(environment).containsEntry("com.sun.jndi.dns.timeout.initial", "2000")
                .containsEntry("com.sun.jndi.dns.timeout.retries", "1")
                .containsEntry("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory")
                .containsEntry("java.naming.provider.url", "dns:");
    }

    /**
     * Constructing the context sends no query, but {@code DnsContextFactory} does read the platform resolver
     * configuration and throws {@link javax.naming.ConfigurationException} when there is none. A runner with no
     * nameserver configured would fail this for a reason that has nothing to do with the code, so it declines rather
     * than fails.
     */
    @Test
    void theLookupContextIsTheJdksOwnDnsProvider() {

        // given
        DirContext context = null;
        try {
            context = new DnsTxtRecords().directoryContext();
        } catch (NamingException noResolverConfigured) {
            abort("no DNS resolver is configured on this machine: " + noResolverConfigured.getMessage());
        }

        // then
        assertThat(context).isNotNull();
        closeQuietly(context);
    }

    private static void closeQuietly(DirContext context) {

        try {
            context.close();
        } catch (NamingException ignored) {
            // the assertion above is the point; a close failure here says nothing about the code under test
        }
    }

    private static DirContext contextReturning(BasicAttribute txt) throws NamingException {

        var context = mock(DirContext.class);
        var attributes = new BasicAttributes();
        attributes.put(txt);
        when(context.getAttributes(eq(NAME), any(String[].class))).thenReturn(attributes);
        return context;
    }

    private static DnsTxtRecords adapterOver(DirContext context) {

        return new DnsTxtRecords() {
            @Override
            DirContext directoryContext() {
                return context;
            }
        };
    }
}
