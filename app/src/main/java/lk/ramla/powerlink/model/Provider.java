package lk.ramla.powerlink.model;

import com.google.firebase.Timestamp;

public class Provider {

    private String uid;
    private String name;
    private String email;
    private String phone;
    private String businessName;

    @Deprecated
    private String location;

    private double latitude;
    private double longitude;
    private String address;

    private String profileImageUrl;
    private String status;
    private float rating;
    private int totalRatings;
    private Timestamp createdAt;

    // Verification documents (the files themselves live in Storage and in the
    // private providers/{uid}/documents subcollection; these are just summary flags)
    private boolean documentsSubmitted;
    private int documentCount;

    public Provider() {
    }

    public Provider(String uid, String name, String email, String phone,
                    String businessName, String location, String profileImageUrl, String status) {
        this.uid = uid;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.businessName = businessName;
        this.location = location;
        this.address = location;
        this.profileImageUrl = profileImageUrl;
        this.status = status;
        this.rating = 0f;
        this.totalRatings = 0;
    }


    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getBusinessName() {
        return businessName;
    }

    public void setBusinessName(String businessName) {
        this.businessName = businessName;
    }

    /**
     * @deprecated Use {@link #getAddress()}
     */
    @Deprecated
    public String getLocation() {
        return location;
    }

    @Deprecated
    public void setLocation(String location) {
        this.location = location;
    }

    public String getProfileImageUrl() {
        return profileImageUrl;
    }

    public void setProfileImageUrl(String profileImageUrl) {
        this.profileImageUrl = profileImageUrl;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public float getRating() {
        return rating;
    }

    public void setRating(float rating) {
        this.rating = rating;
    }

    public int getTotalRatings() {
        return totalRatings;
    }

    public void setTotalRatings(int totalRatings) {
        this.totalRatings = totalRatings;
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
        this.location = address;
    }

    public boolean isDocumentsSubmitted() {
        return documentsSubmitted;
    }

    public void setDocumentsSubmitted(boolean documentsSubmitted) {
        this.documentsSubmitted = documentsSubmitted;
    }

    public int getDocumentCount() {
        return documentCount;
    }

    public void setDocumentCount(int documentCount) {
        this.documentCount = documentCount;
    }

    public boolean hasLocation() {
        return latitude != 0.0 || longitude != 0.0;
    }
}