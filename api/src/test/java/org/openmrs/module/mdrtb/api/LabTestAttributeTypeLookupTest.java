package org.openmrs.module.mdrtb.api;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.openmrs.module.mdrtb.MdrtbConcepts;
import org.openmrs.module.mdrtb.MdrtbTestBase;
import org.openmrs.module.mdrtb.lab.LabTestAttributeType;

/**
 * Tests for {@link LabTestServiceImpl#findAttributeType(List, String)}: callers pass MdrtbConcepts
 * constants (concept UUIDs since 2026-10-08) while lab attribute types are named like the
 * production ones ("MTB RESULT"). The concepts come from the test datasets: 312 MTB RESULT, 272
 * MONTH OF TREATMENT, 54 TUBERCULOSIS SMEAR RESULT.
 */
public class LabTestAttributeTypeLookupTest extends MdrtbTestBase {
	
	private LabTestAttributeType mtbResult;
	
	private LabTestAttributeType monthOfTreatment;
	
	private LabTestAttributeType specimenId;
	
	private List<LabTestAttributeType> types;
	
	@Before
	public void runBeforeEachTest() throws Exception {
		super.initTestData();
		// Coded attribute: datatype_config holds the concept UUID
		mtbResult = type("MTB RESULT", MdrtbConcepts.MTB_RESULT);
		// Number attribute: no concept in datatype_config, found by the concept's name
		monthOfTreatment = type("MONTH OF TREATMENT", "Regex=[0-9]*");
		// Text attribute: found by its name only
		specimenId = type("TUBERCULOSIS SPECIMEN ID", "Regex=[0-9A-Za-z]*");
		types = new ArrayList<>(Arrays.asList(mtbResult, monthOfTreatment, specimenId));
	}
	
	private static LabTestAttributeType type(String name, String datatypeConfig) {
		LabTestAttributeType type = new LabTestAttributeType();
		type.setName(name);
		type.setDatatypeConfig(datatypeConfig);
		return type;
	}
	
	@Test
	public void findAttributeType_shouldFindCodedTypeByConceptUuidInDatatypeConfig() {
		assertSame(mtbResult, LabTestServiceImpl.findAttributeType(types, MdrtbConcepts.MTB_RESULT));
	}
	
	@Test
	public void findAttributeType_shouldFindTypeByTheNameOfTheConcept() {
		assertSame(monthOfTreatment, LabTestServiceImpl.findAttributeType(types, MdrtbConcepts.MONTH_OF_TREATMENT));
	}
	
	@Test
	public void findAttributeType_shouldStillFindTypeByItsName() {
		assertSame(specimenId, LabTestServiceImpl.findAttributeType(types, "tuberculosis specimen id"));
		assertSame(mtbResult, LabTestServiceImpl.findAttributeType(types, "MTB RESULT"));
	}
	
	@Test
	public void findAttributeType_shouldPreferTheNameOverTheDatatypeConfig() {
		// A type whose datatype_config is the MTB RESULT concept, and another named exactly as asked
		LabTestAttributeType namedLikeUuid = type(MdrtbConcepts.MTB_RESULT, "Length=200");
		types.add(namedLikeUuid);
		assertSame(namedLikeUuid, LabTestServiceImpl.findAttributeType(types, MdrtbConcepts.MTB_RESULT));
	}
	
	@Test
	public void findAttributeType_shouldReturnNullWhenNothingMatches() {
		assertNull(LabTestServiceImpl.findAttributeType(types, MdrtbConcepts.SMEAR_RESULT));
		assertNull(LabTestServiceImpl.findAttributeType(types, "NO SUCH ATTRIBUTE"));
		assertNull(LabTestServiceImpl.findAttributeType(types, null));
		assertNull(LabTestServiceImpl.findAttributeType(null, MdrtbConcepts.MTB_RESULT));
	}
}
