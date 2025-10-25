package com.jaiden.steorra.utils;

public final class RakNetConstants {
    public static final int ID_UNCONNECTED_PING = 0x01;
    public static final int ID_UNCONNECTED_PONG = 0x1C;
    public static final int ID_OPEN_CONNECTION_REQUEST_1 = 0x05;
    public static final int ID_OPEN_CONNECTION_REPLY_1 = 0x06;
    public static final int ID_OPEN_CONNECTION_REQUEST_2 = 0x07;
    public static final int ID_OPEN_CONNECTION_REPLY_2 = 0x08;
    public static final int ID_CONNECTED_PING = 0x00;
    public static final int ID_CONNECTED_PONG = 0x03;
    public static final int ID_DATA_PACKET_0 = 0x84;
    public static final int ID_DATA_PACKET_F = 0x8F;
    public static final int ID_ACK = 0xC0;
    public static final int ID_NACK = 0xA0;

    public static final byte[] SERVER_GUID = new byte[] {
            0x12,0x34,0x56,0x78,0x11,0x22,0x33,0x44,0x55,0x66,0x77,0x00,0x00,0x00,0x00,0x01
    };
}
