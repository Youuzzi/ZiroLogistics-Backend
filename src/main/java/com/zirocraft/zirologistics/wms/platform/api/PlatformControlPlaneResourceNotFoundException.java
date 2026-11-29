package com.zirocraft.zirologistics.wms.platform.api;

/** Deliberately generic to avoid disclosing foreign or absent control-plane resources. */
public class PlatformControlPlaneResourceNotFoundException extends RuntimeException {
    public PlatformControlPlaneResourceNotFoundException() {
        super("The requested platform resource was not found");
    }
}
