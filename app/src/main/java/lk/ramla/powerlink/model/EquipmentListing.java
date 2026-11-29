package lk.ramla.powerlink.model;

public class EquipmentListing {

    private final Equipment equipment;
    private final String providerName;

    public EquipmentListing(Equipment equipment, String providerName) {
        this.equipment = equipment;
        this.providerName = providerName;
    }

    public Equipment getEquipment() {
        return equipment;
    }

    public String getProviderName() {
        return providerName;
    }
}
