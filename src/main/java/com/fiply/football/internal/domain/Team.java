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
@Table(name = "teams")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Team {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "api_id", nullable = false, updatable = false)
    private Long apiId;

    @Column(nullable = false)
    private String name;

    @Column(name = "search_name", insertable = false, updatable = false)
    private String searchName;

    private String code;

    private String logo;

    private Boolean national;

    private Team(Long apiId, String name, String code, String logo, Boolean national) {
        this.apiId = apiId;
        this.name = name;
        this.code = code;
        this.logo = logo;
        this.national = national;
    }

    public static Team fromApi(Long apiId, String name, String code, String logo, Boolean national) {
        return new Team(apiId, name, code, logo, national);
    }

    public void updateFromApi(String name, String code, String logo, Boolean national) {
        this.name = name;
        this.code = code;
        this.logo = logo;
        this.national = national;
    }
}
