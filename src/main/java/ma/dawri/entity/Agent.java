package ma.dawri.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("AGENT")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Agent extends User {

    public Agent(String email, String passwordHash, Organization organization) {
        super(email, passwordHash, organization);
    }

    @Override
    public Role getRole() {
        return Role.AGENT;
    }
}
