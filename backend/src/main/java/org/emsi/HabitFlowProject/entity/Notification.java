package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {
    @Id
    @GeneratedValue(strategy= GenerationType.IDENTITY)
    private Long id;
     @ManyToOne
     @JoinColumn( name= "client_id", nullable= false)
    private  Client client;




   @Builder.Default
    private boolean read= false;
    private LocalDateTime createdAt;

   @PrePersist
    protected  void onCreate(){
       this.createdAt= LocalDateTime.now(ZoneId.systemDefault());
   }


    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Notification entity && getId() != null && getId().equals(entity.getId());
    }

    @Override
    public final int hashCode() {
        return Notification.class.hashCode();
    }
}
