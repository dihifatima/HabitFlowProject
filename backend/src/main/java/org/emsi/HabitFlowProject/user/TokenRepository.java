package org.emsi.HabitFlowProject.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TokenRepository extends JpaRepository<Token,Long> {
    Optional<Token> findByToken(String tocken);
    void deleteByUserId(Long id);
    Token findByUserId(Long id);
    @Query("""
    SELECT t FROM Token t
    WHERE t.user.id = :userId
    AND t.expired = false
    AND t.revoked = false
""")
    List<Token> findAllValidTokenByUser(Long userId);
}