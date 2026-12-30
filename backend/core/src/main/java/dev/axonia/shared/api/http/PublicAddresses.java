package dev.axonia.shared.api.http;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Is this address, or everything this host resolves to, on the public internet?
 *
 * <p>
 * The one answer every client and every write check asks before a URL that somebody else chose is stored or fetched, so
 * they cannot disagree on what "private" means.
 *
 * <p>
 * A host that does not resolve is left to the caller, because the right answer differs: a write check accepts it, since
 * a DNS failure is not evidence of anything, and a fetch refuses it, since there is nowhere to send the request.
 */
public final class PublicAddresses {

    /** A host whose last label is a decimal or hexadecimal number is an IPv4 literal to some parser. */
    private static final Pattern IPV4_LITERAL = Pattern.compile("(?i)(?:.*\\.)?(?:\\d+|0x[0-9a-f]*)\\.?");
    private static final String OCTET = "(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
    private static final Pattern DOTTED_DECIMAL = Pattern.compile(OCTET + "(?:\\." + OCTET + "){3}");

    private static final int IPV4_LENGTH = 4;

    /** This network, private, carrier-grade NAT, loopback, link-local, protocol, benchmark, multicast and reserved. */
    private static final List<Range> NOT_PUBLIC_IPV4 = List.of(new Range(0x00000000, 8), new Range(0x0A000000, 8),
            new Range(0x64400000, 10), new Range(0x7F000000, 8), new Range(0xA9FE0000, 16), new Range(0xAC100000, 12),
            new Range(0xC0000000, 24), new Range(0xC0A80000, 16), new Range(0xC6120000, 15), new Range(0xE0000000, 3));

    /** {@code 2000::/3}, the only IPv6 range handed out for the public internet. */
    private static final Range GLOBAL_UNICAST = new Range(0x20000000, 3);

    /** {@code 2001::/23}, Teredo among others, and 6to4: such an address can lead to a private IPv4 one. */
    private static final List<Range> NOT_PUBLIC_IPV6 = List.of(new Range(0x20010000, 23), new Range(0x20020000, 16));

    /**
     * {@code 64:ff9b::/96}. A NAT64 address is judged by the IPv4 address it carries: on an IPv6-only network every
     * public IPv4 host resolves to one.
     */
    private static final byte[] NAT64_PREFIX = {0, 0x64, (byte) 0xff, (byte) 0x9b, 0, 0, 0, 0, 0, 0, 0, 0};

    private PublicAddresses() {
    }

    /**
     * An IPv4 literal in any form but plain dotted decimal is not public, whatever it resolves to here: parsers
     * disagree about which address it names. {@code 0177.0.0.1} is {@code 177.0.0.1} to the JDK and {@code 127.0.0.1}
     * to curl.
     */
    public static boolean isPublicHost(String host) throws UnknownHostException {

        if (IPV4_LITERAL.matcher(host).matches() && !DOTTED_DECIMAL.matcher(host).matches()) {
            return false;
        }
        return Stream.of(InetAddress.getAllByName(host)).allMatch(PublicAddresses::isPublic);
    }

    public static boolean isPublic(InetAddress address) {

        var octets = address.getAddress();
        if (octets.length == IPV4_LENGTH) {
            return isPublicIpv4(octets);
        }
        if (Arrays.equals(octets, 0, NAT64_PREFIX.length, NAT64_PREFIX, 0, NAT64_PREFIX.length)) {
            return isPublicIpv4(Arrays.copyOfRange(octets, NAT64_PREFIX.length, octets.length));
        }
        return GLOBAL_UNICAST.contains(octets) && NOT_PUBLIC_IPV6.stream().noneMatch(range -> range.contains(octets));
    }

    private static boolean isPublicIpv4(byte[] octets) {

        return NOT_PUBLIC_IPV4.stream().noneMatch(range -> range.contains(octets));
    }

    /** The addresses whose first {@code length} bits are those of {@code prefix}, a length of 32 at most. */
    private record Range(int prefix, int length) {

        boolean contains(byte[] octets) {

            return (ByteBuffer.wrap(octets).getInt() ^ prefix) >>> (Integer.SIZE - length) == 0;
        }
    }
}
