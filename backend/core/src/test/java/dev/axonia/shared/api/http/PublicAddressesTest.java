package dev.axonia.shared.api.http;

import java.net.UnknownHostException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PublicAddressesTest {

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "177.0.0.1", "100.63.255.255", "100.128.0.0", "101.64.0.1",
            "[2001:4860:4860::8888]", "[2a00:1450::1]", "[64:ff9b::808:808]", "1.0.0.1", "192.0.1.1", "198.17.255.255",
            "198.20.0.1", "223.255.255.255"})
    void aPublicLiteralIsPublic(String host) throws UnknownHostException {

        assertThat(PublicAddresses.isPublicHost(host)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.0.0.5", "172.16.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0",
            "224.0.0.1", "[::1]", "[::ffff:10.0.0.5]", "[fe80::1]", "[fc00::1]", "[fd00::1]"})
    void aPrivateLiteralIsNotPublic(String host) throws UnknownHostException {

        assertThat(PublicAddresses.isPublicHost(host)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"100.64.0.0", "100.100.100.200", "100.127.255.255", "[::ffff:100.64.0.1]"})
    void aCarrierGradeNatAddressIsNotPublic(String host) throws UnknownHostException {

        assertThat(PublicAddresses.isPublicHost(host)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.1.2.3", "192.0.0.1", "198.18.0.1", "198.19.255.255", "240.0.0.1", "255.255.255.255"})
    void aReservedIpv4AddressIsNotPublic(String host) throws UnknownHostException {

        assertThat(PublicAddresses.isPublicHost(host)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"[64:ff9b::a00:5]", "[64:ff9b::6440:1]", "[64:ff9b:1::a00:5]", "[2002:a00:5::1]",
            "[2001::1]", "[2001:1ff::1]", "[::7f00:1]", "[::ffff:0:a00:5]", "[fe00::1]", "[::]"})
    void anIpv6AddressThatCanCarryAPrivateIpv4AddressIsNotPublic(String host) throws UnknownHostException {

        assertThat(PublicAddresses.isPublicHost(host)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0177.0.0.1", "010.0.0.1", "8.8.8.08", "0x7f.0.0.1", "0x7f000001", "0X8080808", "8.8.8.0x8",
            "2130706433", "134744072", "127.1", "8.8.2056", "8.8.8.8.", "8.8.8.256"})
    void anIpv4LiteralInAnyOtherFormIsNotPublic(String host) throws UnknownHostException {

        assertThat(PublicAddresses.isPublicHost(host)).isFalse();
    }
}
