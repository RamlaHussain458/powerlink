package lk.ramla.powerlink.model;

import com.google.firebase.Timestamp;

public class Equipment {
    private String equipmentId;
    private String providerId;
    private String name;
    private String type;
    private double pricePerDay;
    private String description;
    private String imageUrl;
    private boolean available;
    private Timestamp createdAt;

    public Equipment() {}

    public Equipment(String equipmentId, String providerId, String name, String type,
                     double pricePerDay, String description, String imageUrl, boolean available) {
        this.equipmentId = equipmentId;
        this.providerId = providerId;
        this.name = name;
        this.type = type;
        this.pricePerDay = pricePerDay;
        this.description = description;
        this.imageUrl = imageUrl;
        this.available = available;
    }

    public String getEquipmentId() { return equipmentId; }
    public void setEquipmentId(String equipmentId) { this.equipmentId = equipmentId; }
    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public double getPricePerDay() { return pricePerDay; }
    public void setPricePerDay(double pricePerDay) { this.pricePerDay = pricePerDay; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
