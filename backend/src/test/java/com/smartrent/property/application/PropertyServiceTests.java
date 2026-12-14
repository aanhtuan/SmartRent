package com.smartrent.property.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.smartrent.identity.application.Actor;
import com.smartrent.identity.application.IdentityQueries;
import com.smartrent.identity.domain.AccountRole;
import com.smartrent.property.domain.Property;
import com.smartrent.property.domain.PropertyChange;
import com.smartrent.property.domain.PropertyChangeRepository;
import com.smartrent.property.domain.PropertyRepository;
import com.smartrent.room.application.RoomAccess;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PropertyServiceTests {
  private final PropertyRepository properties = mock(PropertyRepository.class);
  private final PropertyChangeRepository changes = mock(PropertyChangeRepository.class);
  private final PropertyAccess access = mock(PropertyAccess.class);
  private final RoomAccess rooms = mock(RoomAccess.class);
  private final IdentityQueries identities = mock(IdentityQueries.class);
  private final UUID ownerId = UUID.randomUUID();
  private final UUID propertyId = UUID.randomUUID();
  private final Actor owner = new Actor(ownerId, AccountRole.LANDLORD);
  private final Property property = new Property();
  private PropertyService service;

  @BeforeEach
  void setUp() {
    service = new PropertyService(properties, changes, access, rooms, identities);
    property.id = propertyId;
    property.ownerUserId = ownerId;
    property.name = "Old name";
    property.address = "Old address";
    property.status = "ACTIVE";
    when(access.lock(propertyId, owner)).thenReturn(property);
    when(properties.save(property)).thenReturn(property);
    when(identities.email(ownerId)).thenReturn("landlord@smartrent.test");
  }

  @Test
  void recordsChangedFieldsWithAuthenticatedEditorAndBeforeAfterValues() {
    service.update(owner, propertyId, "New name", "New address", null);

    var change = org.mockito.ArgumentCaptor.forClass(PropertyChange.class);
    verify(changes).append(change.capture());
    assertThat(change.getValue().propertyId).isEqualTo(propertyId);
    assertThat(change.getValue().changedByUserId).isEqualTo(ownerId);
    assertThat(change.getValue().changedByEmail).isEqualTo("landlord@smartrent.test");
    assertThat(change.getValue().changes)
        .containsEntry("name", new PropertyChange.FieldChange("Old name", "New name"))
        .containsEntry("address", new PropertyChange.FieldChange("Old address", "New address"))
        .hasSize(2);
    verify(properties).save(property);
  }

  @Test
  void doesNotAppendHistoryWhenValuesDoNotChange() {
    service.update(owner, propertyId, "Old name", null, "ACTIVE");

    verify(properties).save(property);
    verifyNoInteractions(changes);
    verifyNoInteractions(identities);
    verifyNoInteractions(rooms);
  }
}
