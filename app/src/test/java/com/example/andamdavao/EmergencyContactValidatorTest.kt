package com.example.andamdavao

import com.example.andamdavao.data.model.EmergencyContact
import com.example.andamdavao.utils.EmergencyContactValidator
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EmergencyContactValidatorTest {

    private fun contact(
        name: String = "Maria",
        phone: String = "+63 912 345 6789",
        relationship: String = "Sister",
        notes: String = "Call first"
    ) = EmergencyContact(name = name, phone = phone, relationship = relationship, notes = notes)

    @Test
    fun validContact_isAccepted() {
        assertNull(EmergencyContactValidator.validationError(contact()))
        assertNull(
            EmergencyContactValidator.validationError(
                contact(phone = "(082) 123-4567", relationship = "", notes = "")
            )
        )
    }

    @Test
    fun name_mustBeOneToSixtyCharacters() {
        assertNotNull(EmergencyContactValidator.validationError(contact(name = "")))
        assertNotNull(EmergencyContactValidator.validationError(contact(name = "   ")))
        assertNull(EmergencyContactValidator.validationError(contact(name = "A".repeat(60))))
        assertNotNull(EmergencyContactValidator.validationError(contact(name = "A".repeat(61))))
    }

    @Test
    fun phone_mustUseAllowedCharactersAndLength() {
        assertNotNull(EmergencyContactValidator.validationError(contact(phone = "12")))
        assertNull(EmergencyContactValidator.validationError(contact(phone = "123")))
        assertNull(EmergencyContactValidator.validationError(contact(phone = "1234567890")))
        assertNull(EmergencyContactValidator.validationError(contact(phone = "1".repeat(20))))
        assertNull(
            EmergencyContactValidator.validationError(
                contact(phone = "+63 (912) 345-6789")
            )
        )
        assertNotNull(EmergencyContactValidator.validationError(contact(phone = "123456789012345678901")))
        assertNotNull(EmergencyContactValidator.validationError(contact(phone = "call me")))
        assertNotNull(EmergencyContactValidator.validationError(contact(phone = "---")))
    }

    @Test
    fun relationship_hasAFortyCharacterLimit() {
        assertNull(
            EmergencyContactValidator.validationError(
                contact(relationship = "A".repeat(40))
            )
        )
        assertNull(
            EmergencyContactValidator.validationError(
                contact(relationship = "A".repeat(40) + "   ")
            )
        )
        assertNotNull(
            EmergencyContactValidator.validationError(
                contact(relationship = "A".repeat(41))
            )
        )
    }

    @Test
    fun notes_haveATwoHundredCharacterLimit() {
        assertNull(
            EmergencyContactValidator.validationError(contact(notes = "A".repeat(200)))
        )
        assertNull(
            EmergencyContactValidator.validationError(contact(notes = "A".repeat(200) + "   "))
        )
        assertNotNull(
            EmergencyContactValidator.validationError(contact(notes = "A".repeat(201)))
        )
    }
}
