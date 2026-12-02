package com.amienigma.hub.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "forum_category")
public class ForumCategory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, unique = true) public String slug;
    @Column(nullable = false) public String name;
    @Column(nullable = false) public String description;
    @Column(nullable = false) public int position;
}
