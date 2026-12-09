package com.condo.levy;

import com.condo.common.ScopedRepository;

public interface LevyRepository extends ScopedRepository<Levy> {
    boolean existsByNameIgnoreCase(String name);
}
