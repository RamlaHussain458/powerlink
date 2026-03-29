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

    private double latitude;
    private double longitude;
    private String address;

    public Equipment() {
    }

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


    public String getEquipmentId() {
        return equipmentId;
    }

    public void setEquipmentId(String id) {
        this.equipmentId = id;
    }

    public String getProviderId() {
        return providerId;
    }

    public void setProviderId(String id) {
        this.providerId = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public double getPricePerDay() {
        return pricePerDay;
    }

    public void setPricePerDay(double price) {
        this.pricePerDay = price;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String desc) {
        this.description = desc;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String url) {
        this.imageUrl = url;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp ts) {
        this.createdAt = ts;
    }


    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double lat) {
        this.latitude = lat;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double lng) {
        this.longitude = lng;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public boolean hasOwnLocation() {
        return latitude != 0.0 || longitude != 0.0;
    }
}