package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Data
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
       this.createdAt= LocalDateTime.now();
   }


 }
