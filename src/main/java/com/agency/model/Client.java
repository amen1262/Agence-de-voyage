package com.agency.model;

public class Client {

    private final int id;
    private final String lastName;
    private final String firstName;
    private final String email;
    private final String phone;
    private final String address;

    public Client(int id, String lastName, String firstName, String email, String phone, String address) {
        this.id = id;
        this.lastName = lastName;
        this.firstName = firstName;
        this.email = email;
        this.phone = phone;
        this.address = address;
    }

    public Client(String lastName, String firstName, String email, String phone, String address) {
        this(0, lastName, firstName, email, phone, address);
    }

    public int getId() {
        return id;
    }

    public String getLastName() {
        return lastName;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getAddress() {
        return address;
    }
}
