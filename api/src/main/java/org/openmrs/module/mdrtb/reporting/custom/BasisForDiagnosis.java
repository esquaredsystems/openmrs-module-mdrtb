package org.openmrs.module.mdrtb.reporting.custom;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.openmrs.Concept;
import org.openmrs.PatientProgram;
import org.openmrs.api.context.Context;
import org.openmrs.module.mdrtb.MdrtbConcepts;
import org.openmrs.module.mdrtb.MdrtbConstants;
import org.openmrs.module.mdrtb.MdrtbUtil;
import org.openmrs.module.mdrtb.api.LabTestService;
import org.openmrs.module.mdrtb.api.MdrtbService;
import org.openmrs.module.mdrtb.form.custom.CultureForm;
import org.openmrs.module.mdrtb.form.custom.DSTForm;
import org.openmrs.module.mdrtb.form.custom.HAIN2Form;
import org.openmrs.module.mdrtb.form.custom.HAINForm;
import org.openmrs.module.mdrtb.form.custom.SmearForm;
import org.openmrs.module.mdrtb.form.custom.XpertForm;
import org.openmrs.module.mdrtb.lab.LabTest;
import org.openmrs.module.mdrtb.lab.LabTestAttribute;
import org.openmrs.module.mdrtb.specimen.DstResult;

/**
 * Basis for diagnosis of one patient program, worked out from ALL its lab results (any month of
 * treatment). Shown in the End of Treatment report. Rules agreed 2026-12-17:
 * <ul>
 * <li>Bacteriologically diagnosed when any test is positive:
 * <ul>
 * <li>smear: TUBERCULOSIS SMEAR RESULT in MdrtbUtil.getPositiveResultConcepts(), or MICROSCOPY
 * RESULT 1-19 AFB, 1+, 2+, 3+ (both are read)</li>
 * <li>culture: TUBERCULOSIS CULTURE RESULT in MdrtbUtil.getPositiveResultConcepts() only</li>
 * <li>Xpert MTB/RIF, HAIN, HAIN2: MTB RESULT = MTB POSITIVE</li>
 * <li>Xpert Ultra: POSITIVE (+) /S, /R, /I or /TRACE; Xpert XDR: POSITIVE (+)</li>
 * </ul>
 * </li>
 * <li>Resistant when resistance is found by: Xpert MTB/RIF (RIFAMPICIN RESULT = DETECTED), Xpert
 * Ultra (/R), Xpert XDR (any drug RESISTANT (R)) or DST (any drug RESISTANT). HAIN and HAIN2
 * resistance does NOT count. Resistance can only be found in TB bacteria, so a resistant case is
 * bacteriologically diagnosed even if no other test is positive.</li>
 * <li>Tested for resistance: Xpert RIF DETECTED / NOT DETECTED, Ultra /S or /R, any XDR drug S or
 * R, any DST drug RESISTANT or SUSCEPTIBLE. (UNDETERMINED, Ultra /I and TRACE, INDETERMINATE do
 * not count.)</li>
 * <li>Positive and no resistance found: DOTS -> Susceptible. MDR-TB -> Susceptible only when it
 * was tested for resistance, otherwise Pending (an MDR-TB case not tested for resistance makes no
 * sense, so the result is still awaited).</li>
 * <li>Not positive -> Clinically diagnosed. No lab result at all -> no answer here
 * ({@link #getMessageKey(boolean)} returns null), and the report falls back to Form 89.</li>
 * </ul>
 * The answers are message keys; the web app translates them.
 */
public class BasisForDiagnosis {
	
	public static final String CLINICAL = "mdrtb.eot.diagnosis.clinical";
	
	public static final String BAC_SUSCEPTIBLE = "mdrtb.eot.diagnosis.bacSusceptible";
	
	public static final String BAC_RESISTANT = "mdrtb.eot.diagnosis.bacResistant";
	
	public static final String BAC_PENDING = "mdrtb.eot.diagnosis.bacPending";
	
	private static final Set<String> POSITIVE_MICROSCOPY = new HashSet<>(Arrays.asList(MdrtbConcepts.AFB_1,
	    MdrtbConcepts.AFB_2, MdrtbConcepts.AFB_3, MdrtbConcepts.AFB_4, MdrtbConcepts.AFB_5, MdrtbConcepts.AFB_6,
	    MdrtbConcepts.AFB_7, MdrtbConcepts.AFB_8, MdrtbConcepts.AFB_9, MdrtbConcepts.AFB_10, MdrtbConcepts.AFB_11,
	    MdrtbConcepts.AFB_12, MdrtbConcepts.AFB_13, MdrtbConcepts.AFB_14, MdrtbConcepts.AFB_15, MdrtbConcepts.AFB_16,
	    MdrtbConcepts.AFB_17, MdrtbConcepts.AFB_18, MdrtbConcepts.AFB_19, MdrtbConcepts.ONE_PLUS, MdrtbConcepts.TWO_PLUS,
	    MdrtbConcepts.THREE_PLUS));
	
	private static final Set<String> POSITIVE_ULTRA = new HashSet<>(Arrays.asList(
	    MdrtbConcepts.ULTRA_POSITIVE_SUSCEPTIBLE, MdrtbConcepts.ULTRA_POSITIVE_RESISTANT,
	    MdrtbConcepts.ULTRA_POSITIVE_INDETERMINATE, MdrtbConcepts.ULTRA_POSITIVE_TRACE));
	
	/** The six drug results of Xpert XDR */
	private static final List<String> XDR_DRUGS = Arrays.asList(MdrtbConcepts.XDR_ISONIAZID,
	    MdrtbConcepts.XDR_FLUOROQUINOLONES, MdrtbConcepts.XDR_AMIKACIN, MdrtbConcepts.XDR_CAPREOMYCIN,
	    MdrtbConcepts.XDR_KANAMYCIN, MdrtbConcepts.XDR_PROTHIONAMIDE_ETHIONAMIDE);
	
	/** UUIDs of the smear / culture results counted as positive (MdrtbUtil.getPositiveResultConcepts) */
	private final Set<String> positiveSmearOrCulture;
	
	private boolean hasLabResults;
	
	private boolean positive;
	
	private boolean resistanceTested;
	
	private boolean resistant;
	
	BasisForDiagnosis(Collection<Concept> positiveSmearOrCultureResults) {
		positiveSmearOrCulture = new HashSet<>();
		for (Concept concept : positiveSmearOrCultureResults) {
			if (concept != null) {
				positiveSmearOrCulture.add(concept.getUuid());
			}
		}
	}
	
	/** Reads every lab result of the patient program. A null program has no lab results. */
	public static BasisForDiagnosis forProgram(Integer patientProgramId) {
		BasisForDiagnosis basis = new BasisForDiagnosis(MdrtbUtil.getPositiveResultConcepts());
		if (patientProgramId == null) {
			return basis;
		}
		PatientProgram program = Context.getProgramWorkflowService().getPatientProgram(patientProgramId);
		if (program == null) {
			return basis;
		}
		MdrtbService service = Context.getService(MdrtbService.class);
		for (SmearForm smear : service.getSmearForms(patientProgramId)) {
			basis.addSmear(smear.getSmearResult(), smear.getMicroscopyResult());
		}
		for (CultureForm culture : service.getCultureForms(patientProgramId)) {
			basis.addCulture(culture.getCultureResult());
		}
		for (XpertForm xpert : service.getXpertForms(patientProgramId)) {
			basis.addMtbResult(xpert.getMtbResult());
			basis.addXpertRifResult(xpert.getRifResult());
		}
		// HAIN and HAIN2: only their MTB result counts, never their resistance results
		for (HAINForm hain : service.getHAINForms(patientProgramId)) {
			basis.addMtbResult(hain.getMtbResult());
		}
		for (HAIN2Form hain2 : service.getHAIN2Forms(patientProgramId)) {
			basis.addMtbResult(hain2.getMtbResult());
		}
		for (DSTForm dst : service.getDstForms(patientProgramId)) {
			for (DstResult result : dst.getResultsList()) {
				basis.addDstResult(result.getResult());
			}
		}
		// Xpert Ultra and Xpert XDR exist only as lab tests (COMMON TEST), with no form class
		LabTestService labTestService = Context.getService(LabTestService.class);
		for (LabTest labTest : labTestService.getLabTests(program.getPatient(), labTestService.getCommonTestType(),
		    program)) {
			if (labTestService.hasAttributeInGroup(labTest, MdrtbConstants.XPERT_ULTRA_TEST_GROUP)) {
				basis.addXpertUltraResult(conceptValue(labTestService.getXpertUltraAttributeByTestAndName(labTest,
				    MdrtbConcepts.XPERT_ULTRA_RESULT)));
			}
			if (labTestService.hasAttributeInGroup(labTest, MdrtbConstants.XPERT_XDR_TEST_GROUP)) {
				basis.addXpertXdrResult(conceptValue(labTestService.getXpertXdrAttributeByTestAndName(labTest,
				    MdrtbConcepts.XPERT_XDR_RESULT)));
				for (String drug : XDR_DRUGS) {
					basis.addXpertXdrDrugResult(conceptValue(labTestService.getXpertXdrAttributeByTestAndName(labTest,
					    drug)));
				}
			}
		}
		return basis;
	}
	
	private static Concept conceptValue(LabTestAttribute attribute) {
		return attribute != null && attribute.getValue() instanceof Concept ? (Concept) attribute.getValue() : null;
	}
	
	/**
	 * The message key of the basis for diagnosis, or null when the program has no lab result at all
	 * (the report then uses Form 89).
	 * 
	 * @param mdrtb true for an MDR-TB program (TB03u), false for DOTS (TB03)
	 */
	public String getMessageKey(boolean mdrtb) {
		if (resistant) {
			return BAC_RESISTANT;
		}
		if (positive) {
			if (mdrtb && !resistanceTested) {
				return BAC_PENDING;
			}
			return BAC_SUSCEPTIBLE;
		}
		if (hasLabResults) {
			return CLINICAL;
		}
		return null;
	}
	
	private static boolean is(Concept concept, String uuid) {
		return concept != null && uuid.equals(concept.getUuid());
	}
	
	/** Remembers that a result was recorded; false when there is none */
	private boolean recorded(Concept result) {
		if (result == null) {
			return false;
		}
		hasLabResults = true;
		return true;
	}
	
	void addSmear(Concept smearResult, Concept microscopyResult) {
		if (recorded(smearResult) && positiveSmearOrCulture.contains(smearResult.getUuid())) {
			positive = true;
		}
		if (recorded(microscopyResult) && POSITIVE_MICROSCOPY.contains(microscopyResult.getUuid())) {
			positive = true;
		}
	}
	
	void addCulture(Concept cultureResult) {
		if (recorded(cultureResult) && positiveSmearOrCulture.contains(cultureResult.getUuid())) {
			positive = true;
		}
	}
	
	/** MTB RESULT of Xpert MTB/RIF, HAIN or HAIN2 */
	void addMtbResult(Concept mtbResult) {
		if (recorded(mtbResult) && is(mtbResult, MdrtbConcepts.MTB_POSITIVE)) {
			positive = true;
		}
	}
	
	/** RIFAMPICIN RESULT of Xpert MTB/RIF: DETECTED means rifampicin resistance was detected */
	void addXpertRifResult(Concept rifResult) {
		if (!recorded(rifResult)) {
			return;
		}
		if (is(rifResult, MdrtbConcepts.DETECTED)) {
			resistanceTested = true;
			resistant = true;
		} else if (is(rifResult, MdrtbConcepts.NOT_DETECTED)) {
			resistanceTested = true;
		}
	}
	
	void addXpertUltraResult(Concept ultraResult) {
		if (!recorded(ultraResult)) {
			return;
		}
		if (POSITIVE_ULTRA.contains(ultraResult.getUuid())) {
			positive = true;
		}
		if (is(ultraResult, MdrtbConcepts.ULTRA_POSITIVE_RESISTANT)) {
			resistanceTested = true;
			resistant = true;
		} else if (is(ultraResult, MdrtbConcepts.ULTRA_POSITIVE_SUSCEPTIBLE)) {
			resistanceTested = true;
		}
	}
	
	void addXpertXdrResult(Concept xdrResult) {
		if (recorded(xdrResult) && is(xdrResult, MdrtbConcepts.XDR_POSITIVE)) {
			positive = true;
		}
	}
	
	/** One of the six Xpert XDR drug results: RESISTANT (R) or SENSITIVE (S) */
	void addXpertXdrDrugResult(Concept drugResult) {
		if (!recorded(drugResult)) {
			return;
		}
		if (is(drugResult, MdrtbConcepts.XDR_RESISTANT)) {
			resistanceTested = true;
			resistant = true;
		} else if (is(drugResult, MdrtbConcepts.XDR_SENSITIVE)) {
			resistanceTested = true;
		}
	}
	
	/**
	 * One DST drug result: RESISTANT / SUSCEPTIBLE from the lab module, or RESISTANT TO / SUSCEPTIBLE
	 * TO TUBERCULOSIS DRUG from old specimen-collection encounters
	 */
	void addDstResult(Concept drugResult) {
		if (!recorded(drugResult)) {
			return;
		}
		if (is(drugResult, MdrtbConcepts.RESISTANT) || is(drugResult, MdrtbConcepts.RESISTANT_TO_TB_DRUG)) {
			resistanceTested = true;
			resistant = true;
		} else if (is(drugResult, MdrtbConcepts.SUSCEPTIBLE) || is(drugResult, MdrtbConcepts.SUSCEPTIBLE_TO_TB_DRUG)) {
			resistanceTested = true;
		}
	}
}
