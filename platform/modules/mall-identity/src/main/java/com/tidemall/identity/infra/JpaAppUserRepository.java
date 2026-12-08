package com.tidemall.identity.infra;

import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaAppUserRepository extends JpaRepository<AppUser, UUID>, AppUserRepository {

    @Override
    @Query("select u from AppUser u where u.id in :ids")
    List<AppUser> findByIds(@Param("ids") Collection<UUID> ids);

    @Override
    Optional<AppUser> findByPrimaryWallet(String wallet);

    @Override
    Optional<AppUser> findByUserNo(long userNo);

    @Override
    Optional<AppUser> findByInviteCode(String inviteCode);

    @Override
    long countByReferrerId(UUID referrerId);

    @Override
    List<AppUser> findTop50ByReferrerIdOrderByInvitedAtDesc(UUID referrerId);

    @Override
    @Query("select u from AppUser u where lower(coalesce(u.primaryWallet, '')) like :keyword "
            + "or lower(coalesce(u.nickname, '')) like :keyword")
    List<AppUser> search(@Param("keyword") String keywordPattern, Pageable pageable);

    @Override
    @Query("select distinct u from AppUser u join u.roles r where r in :roles order by u.createdAt desc")
    List<AppUser> findByRoleIn(@Param("roles") Collection<String> roles);

    @Override
    @Query(value = """
            with recursive team as (
                select id from identity.app_user where referrer_id = :userId
                union all
                select u.id from identity.app_user u
                join team t on u.referrer_id = t.id
            )
            select id from team
            """, nativeQuery = true)
    List<UUID> findTeamMemberIds(@Param("userId") UUID userId);
}
