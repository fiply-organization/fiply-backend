package com.fiply.football.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "leagues")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class League {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "api_id", nullable = false, updatable = false)
    private Long apiId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String type;

    private String logo;

    @Column(name = "country_name", nullable = false)
    private String countryName;

    @Column(name = "country_code")
    private String countryCode;

    @Column(name = "country_flag")
    private String countryFlag;

    private League(Long apiId, String name, String type, String logo,
                   String countryName, String countryCode, String countryFlag) {
        this.apiId = apiId;
        this.name = name;
        this.type = type;
        this.logo = logo;
        this.countryName = countryName;
        this.countryCode = countryCode;
        this.countryFlag = countryFlag;
    }

    public static League fromApi(Long apiId, String name, String type, String logo,
                                 String countryName, String countryCode, String countryFlag) {
        return new League(apiId, name, type, logo, countryName, countryCode, countryFlag);
    }

    public void updateFromApi(String name, String type, String logo,
                              String countryName, String countryCode, String countryFlag) {
        this.name = name;
        this.type = type;
        this.logo = logo;
        this.countryName = countryName;
        this.countryCode = countryCode;
        this.countryFlag = countryFlag;
    }
}
