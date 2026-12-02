package com.amienigma.hub.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "project")
public class Project {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, unique = true) public String slug;
    @Column(nullable = false) public String name;
    @Column(nullable = false) public String kind;
    @Column(nullable = false) public String status;
    @Column(nullable = false) public String accent;
    public String url;
    @Column(nullable = false) public boolean embed;
    @Column(nullable = false) public String tagline;
    @Column(nullable = false, length = 2000) public String description;
    @Column(nullable = false) public int position;
}
