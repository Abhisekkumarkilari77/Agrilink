package com.agrilink.repository;

import com.agrilink.entity.payment.Withdrawal;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WithdrawalRepository extends MongoRepository<Withdrawal, String> {
    List<Withdrawal> findByUserId(String userId);
}
