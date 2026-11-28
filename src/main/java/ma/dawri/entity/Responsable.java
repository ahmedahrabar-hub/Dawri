package ma.dawri.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("RESPONSABLE")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Responsable extends User {

    public Responsable(String email, String passwordHash, Organization organization) {
        super(email, passwordHash, organization);
    }

    @Override
    public Role getRole() {
        return Role.RESPONSABLE;
    }
}
