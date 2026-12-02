package com.amienigma.hub.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "poll_option")
public class PollOption {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "poll_id", nullable = false) public Long pollId;
    @Column(nullable = false, length = 100) public String label;
    @Column(nullable = false) public int position;
}
