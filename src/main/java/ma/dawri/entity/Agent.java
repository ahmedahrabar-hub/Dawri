package ma.dawri.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.Getter;
import lombok.Setter;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("AGENT")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Agent extends User {

    @Getter
    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_counter_id", unique = true)
    private Counter counter;

    public Agent(String email, String passwordHash, Organization organization) {
        super(email, passwordHash, organization);
    }

    @Override
    public Role getRole() {
        return Role.AGENT;
    }
}
