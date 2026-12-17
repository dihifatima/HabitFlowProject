package org.emsi.HabitFlowProject.user;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;

import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Builder
public class Token {
    @Id @GeneratedValue
    private Long id;
    @Column(length = 2048)
    private String token; // → The actual JWT string OR the 6-digit activation code
    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime createAt;
    private LocalDateTime expiredAt; // → For activation tokens: 15 minutes from creation
    private LocalDateTime validateAt; // → Set when user clicks activation link
    private boolean expired; // → true = this JWT is no longer valid
    private boolean revoked; // → true = manually invalidated (logout)
    @ManyToOne
    @JoinColumn(
            name = "user_id",nullable = false
    )
    private User user;
    // → Each token belongs to one user
    // → Creates "user_id" foreign key column in token table
    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Token entity && getId() != null && getId().equals(entity.getId());
    }

    @Override
    public final int hashCode() {
        return Token.class.hashCode();
    }
}
