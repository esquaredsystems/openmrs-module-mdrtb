package org.openmrs.module.mdrtb.reporting.custom;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;

import org.junit.Before;
import org.junit.Test;
import org.openmrs.Concept;
import org.openmrs.module.mdrtb.MdrtbConcepts;

/**
 * The rules of {@link BasisForDiagnosis} (agreed 2026-12-17), on results given directly. No
 * database: a result is a Concept with the UUID of the real answer. The positive smear / culture
 * answers are the ones MdrtbUtil.getPositiveResultConcepts() returns.
 */
public class BasisForDiagnosisTest {
	
	private BasisForDiagnosis basis;
	
	private static Concept concept(String uuid) {
		Concept concept = new Concept();
		concept.setUuid(uuid);
		return concept;
	}
	
	/** An answer that is not in any of the positive / resistant / tested lists */
	private static Concept other() {
		return concept("00000000-0000-0000-0000-000000000000");
	}
	
	@Before
	public void setUp() {
		basis = new BasisForDiagnosis(Arrays.asList(concept(MdrtbConcepts.STRONGLY_POSITIVE),
		    concept(MdrtbConcepts.MODERATELY_POSITIVE), concept(MdrtbConcepts.WEAKLY_POSITIVE),
		    concept(MdrtbConcepts.POSITIVE), concept(MdrtbConcepts.SCANTY), concept(MdrtbConcepts.LOWAFB), null));
	}
	
	private void assertKeys(String dotsKey, String mdrKey) {
		assertEquals("DOTS", dotsKey, basis.getMessageKey(false));
		assertEquals("MDR-TB", mdrKey, basis.getMessageKey(true));
	}
	
	@Test
	public void noLabResult_shouldGiveNoKeySoTheReportUsesForm89() {
		basis.addSmear(null, null);
		basis.addCulture(null);
		basis.addMtbResult(null);
		basis.addXpertRifResult(null);
		basis.addXpertUltraResult(null);
		basis.addXpertXdrResult(null);
		basis.addXpertXdrDrugResult(null);
		basis.addDstResult(null);
		assertNull(basis.getMessageKey(false));
		assertNull(basis.getMessageKey(true));
	}
	
	@Test
	public void negativeResults_shouldBeClinicallyDiagnosed() {
		basis.addSmear(concept(MdrtbConcepts.NEGATIVE), null);
		basis.addCulture(concept(MdrtbConcepts.NEGATIVE));
		basis.addMtbResult(other());
		assertKeys(BasisForDiagnosis.CLINICAL, BasisForDiagnosis.CLINICAL);
	}
	
	@Test
	public void positiveSmearResult_shouldBeSusceptibleForDotsAndPendingForMdr() {
		basis.addSmear(concept(MdrtbConcepts.SCANTY), null);
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
	}
	
	@Test
	public void microscopyResult_shouldCountAfbAndPlusAsPositive() {
		basis.addSmear(null, concept(MdrtbConcepts.AFB_7));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
		setUp();
		basis.addSmear(concept(MdrtbConcepts.NEGATIVE), concept(MdrtbConcepts.THREE_PLUS));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
		setUp();
		basis.addSmear(null, concept(MdrtbConcepts.NEGATIVE));
		assertKeys(BasisForDiagnosis.CLINICAL, BasisForDiagnosis.CLINICAL);
	}
	
	@Test
	public void culture_shouldCountOnlyThePositiveResultConcepts() {
		basis.addCulture(other()); // e.g. GROWTH, which is not in getPositiveResultConcepts()
		assertKeys(BasisForDiagnosis.CLINICAL, BasisForDiagnosis.CLINICAL);
		basis.addCulture(concept(MdrtbConcepts.STRONGLY_POSITIVE));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
	}
	
	@Test
	public void xpert_shouldUseMtbResultAndRifResult() {
		basis.addMtbResult(concept(MdrtbConcepts.MTB_POSITIVE));
		basis.addXpertRifResult(concept(MdrtbConcepts.UNDETERMINED));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
		basis.addXpertRifResult(concept(MdrtbConcepts.NOT_DETECTED));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_SUSCEPTIBLE);
		basis.addXpertRifResult(concept(MdrtbConcepts.DETECTED));
		assertKeys(BasisForDiagnosis.BAC_RESISTANT, BasisForDiagnosis.BAC_RESISTANT);
	}
	
	@Test
	public void xpertUltra_shouldCountEveryPositiveAndOnlySOrRAsTested() {
		basis.addXpertUltraResult(concept(MdrtbConcepts.ULTRA_POSITIVE_TRACE));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
		basis.addXpertUltraResult(concept(MdrtbConcepts.ULTRA_POSITIVE_INDETERMINATE));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
		basis.addXpertUltraResult(concept(MdrtbConcepts.ULTRA_POSITIVE_SUSCEPTIBLE));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_SUSCEPTIBLE);
		basis.addXpertUltraResult(concept(MdrtbConcepts.ULTRA_POSITIVE_RESISTANT));
		assertKeys(BasisForDiagnosis.BAC_RESISTANT, BasisForDiagnosis.BAC_RESISTANT);
	}
	
	@Test
	public void xpertUltraNegative_shouldBeClinicallyDiagnosed() {
		basis.addXpertUltraResult(other());
		assertKeys(BasisForDiagnosis.CLINICAL, BasisForDiagnosis.CLINICAL);
	}
	
	@Test
	public void xpertXdr_shouldCountAnyDrugResistance() {
		basis.addXpertXdrResult(concept(MdrtbConcepts.XDR_POSITIVE));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
		basis.addXpertXdrDrugResult(concept(MdrtbConcepts.XDR_SENSITIVE));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_SUSCEPTIBLE);
		basis.addXpertXdrDrugResult(concept(MdrtbConcepts.XDR_RESISTANT));
		assertKeys(BasisForDiagnosis.BAC_RESISTANT, BasisForDiagnosis.BAC_RESISTANT);
	}
	
	@Test
	public void dst_shouldCountLabAndOldResistanceAnswers() {
		basis.addDstResult(concept(MdrtbConcepts.RESISTANT));
		assertKeys(BasisForDiagnosis.BAC_RESISTANT, BasisForDiagnosis.BAC_RESISTANT);
		setUp();
		basis.addDstResult(concept(MdrtbConcepts.RESISTANT_TO_TB_DRUG));
		assertKeys(BasisForDiagnosis.BAC_RESISTANT, BasisForDiagnosis.BAC_RESISTANT);
	}
	
	@Test
	public void dstSusceptible_shouldMakeAPositiveMdrCaseSusceptible() {
		basis.addSmear(concept(MdrtbConcepts.STRONGLY_POSITIVE), null);
		basis.addDstResult(concept(MdrtbConcepts.SUSCEPTIBLE));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_SUSCEPTIBLE);
		setUp();
		basis.addSmear(concept(MdrtbConcepts.STRONGLY_POSITIVE), null);
		basis.addDstResult(concept(MdrtbConcepts.SUSCEPTIBLE_TO_TB_DRUG));
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_SUSCEPTIBLE);
	}
	
	@Test
	public void dstIndeterminate_shouldNotCountAsTested() {
		basis.addMtbResult(concept(MdrtbConcepts.MTB_POSITIVE));
		basis.addDstResult(other()); // e.g. INDETERMINATE
		assertKeys(BasisForDiagnosis.BAC_SUSCEPTIBLE, BasisForDiagnosis.BAC_PENDING);
	}
	
	@Test
	public void resistanceOnly_shouldStillBeBacteriologicallyResistant() {
		basis.addSmear(concept(MdrtbConcepts.NEGATIVE), null);
		basis.addXpertRifResult(concept(MdrtbConcepts.DETECTED));
		assertKeys(BasisForDiagnosis.BAC_RESISTANT, BasisForDiagnosis.BAC_RESISTANT);
	}
}
