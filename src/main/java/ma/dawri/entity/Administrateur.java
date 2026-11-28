package ma.dawri.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("ADMINISTRATEUR")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Administrateur extends User {

    public Administrateur(String email, String passwordHash, Organization organization) {
        super(email, passwordHash, organization);
    }

    @Override
    public Role getRole() {
        return Role.ADMINISTRATEUR;
    }
}
