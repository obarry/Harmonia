package com.harmonia.wavestation.model;

import java.util.Arrays;

/**
 * Global settings of the device: the {@code system} structure (appendix 4, 5.8) at the start of
 * a System Setup dump. Harmonia reads it at connection to check that the SR accepts parameter
 * changes (MIDI › Param): when it does not, real-time editing is silently ignored.
 * <p>
 * The data is kept whole: if the dump holds more than the {@code system} structure, the rest is
 * sent back unchanged.
 */
public final class SystemSetup {

    private final byte[] data;
    private final Struct system;

    /** Settings decoded from the data of a System Setup dump (at least 34 bytes). */
    public SystemSetup(byte[] data) {
        this.data = data.clone();
        this.system = new Struct(Layouts.SYSTEM, this.data, 0);
    }

    /** Raw access to a field of the {@code system} structure, e.g. {@code get("midi_base")}. */
    public int get(String field) {
        return system.get(field);
    }

    public void set(String field, int value) {
        system.set(field, value);
    }

    /** MIDI › Param values, as measured on the device (test T12). */
    public static final int PARAM_DISABLED = 0;
    public static final int PARAM_RECEIVE = 1;
    public static final int PARAM_TRANSMIT = 2;
    public static final int PARAM_RECEIVE_AND_TRANSMIT = 3;

    /** MIDI › Param: 0 disabled, 1 receive, 2 transmit, 3 receive and transmit. */
    public int getParamEnable() {
        return system.get("param_enable");
    }

    /**
     * True if the SR applies the parameter changes it receives (RECEIVE or RECV&TRANS). With
     * DISABLE or TRANSMIT, real-time editing is silently ignored.
     */
    public boolean isParamReceived() {
        return (getParamEnable() & PARAM_RECEIVE) != 0;
    }

    public void setParamEnable(int value) {
        system.set("param_enable", value);
    }

    /** Name shown by the SR for a MIDI › Param value. */
    public static String paramName(int value) {
        return switch (value) {
            case PARAM_DISABLED -> "DISABLE";
            case PARAM_RECEIVE -> "RECEIVE";
            case PARAM_TRANSMIT -> "TRANSMIT";
            case PARAM_RECEIVE_AND_TRANSMIT -> "RECV&TRANS";
            default -> "? (" + value + ")";
        };
    }

    /** MIDI basic channel, 0-15. */
    public int getMidiBase() {
        return system.get("midi_base");
    }

    /** The data, with the changes made, for {@link Dumps#encodeSystemSetup}. */
    public byte[] toBytes() {
        byte[] out = Arrays.copyOf(data, data.length);
        byte[] sys = system.toBytes();
        System.arraycopy(sys, 0, out, 0, sys.length);
        return out;
    }

    @Override
    public String toString() {
        return "System setup: MIDI base " + (getMidiBase() + 1) + ", param " + paramName(getParamEnable()) + " (" + data.length
                + " bytes)";
    }
}
