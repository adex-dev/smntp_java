package com.akmadnudin.gateway;

import java.io.*;
import java.net.*;
import javax.net.SocketFactory;

/**
 * The original name remains the TLS peer name. The TCP address is pinned to the validated DNS
 * answer so a rebinding cannot target local services.
 */
final class PublicSockets extends SocketFactory {
    private final InetAddress address;
    private final int port;

    PublicSockets(InetAddress address, int port) {
        requirePublic(address);
        this.address = address;
        this.port = port;
    }

    static void requirePublic(InetAddress address) {
        Guard.require(
                !address.isAnyLocalAddress()
                        && !address.isLinkLocalAddress()
                        && !address.isLoopbackAddress()
                        && !address.isMulticastAddress()
                        && !address.isSiteLocalAddress());
        byte[] b = address.getAddress();
        int a = b[0] & 255, next = b[1] & 255;
        if (b.length == 4) {
            Guard.require(
                    a > 0
                            && a < 224
                            && !(a == 100 && next >= 64 && next <= 127)
                            && !(a == 192 && (next == 0 || next == 88))
                            && !(a == 198 && (next == 18 || next == 19 || next == 51))
                            && !(a == 203 && next == 0 && (b[2] & 255) == 113));
        } else {
            Guard.require(
                    (a & 224) == 32
                            && !(a == 32 && next == 2)
                            && !(a == 32
                                    && next == 1
                                    && (b[2] == 0 || (b[2] == 13 && b[3] == (byte) 184))));
        }
    }

    public Socket createSocket() {
        return new Socket(Proxy.NO_PROXY) {
            @Override
            public void connect(SocketAddress endpoint, int timeout) throws IOException {
                if (!(endpoint instanceof InetSocketAddress remote) || remote.getPort() != port)
                    throw new ConnectException("Unexpected relay port");
                super.connect(new InetSocketAddress(address, port), timeout);
            }
        };
    }

    private Socket rejected() throws IOException {
        throw new IOException("Unsupported socket creation");
    }

    public Socket createSocket(String h, int p) throws IOException {
        return rejected();
    }

    public Socket createSocket(String h, int p, InetAddress a, int n) throws IOException {
        return rejected();
    }

    public Socket createSocket(InetAddress h, int p) throws IOException {
        return rejected();
    }

    public Socket createSocket(InetAddress h, int p, InetAddress a, int n) throws IOException {
        return rejected();
    }
}
