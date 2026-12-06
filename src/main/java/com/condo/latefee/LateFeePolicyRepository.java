package com.condo.latefee;

import com.condo.common.ScopedRepository;
import java.util.Optional;

public interface LateFeePolicyRepository extends ScopedRepository<LateFeePolicy> {
    Optional<LateFeePolicy> findFirstByOrderByCreatedAtAsc();
}
