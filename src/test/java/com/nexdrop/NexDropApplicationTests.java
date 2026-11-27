package com.nexdrop;

import com.nexdrop.domain.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class NexDropApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("Context loads successfully")
    void contextLoads() {
        assertThat(applicationContext).isNotNull();
    }

    @Test
    @DisplayName("Scenarios 1 & 4: Normal/Test startup does not register TestFixtureDataInitializer and creates 0 fixture users")
    void normalStartupDoesNotCreateFixtureUsers() {
        // Assert testFixtureDataInitializer is not registered when 'test-fixtures' profile is absent
        assertThat(applicationContext.containsBean("testFixtureDataInitializer")).isFalse();
        // Assert no fixture users are seeded
        assertThat(userRepository.count()).isEqualTo(0);
    }
}
