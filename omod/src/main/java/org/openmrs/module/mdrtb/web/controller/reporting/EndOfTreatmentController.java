package org.openmrs.module.mdrtb.web.controller.reporting;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import org.openmrs.Concept;
import org.openmrs.ConceptName;
import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.api.context.Context;
import org.openmrs.module.mdrtb.MdrtbConstants;
import org.openmrs.module.mdrtb.api.MdrtbService;
import org.openmrs.module.mdrtb.form.custom.EndOfTreatmentForm;
import org.openmrs.module.mdrtb.form.custom.Form89;
import org.openmrs.module.mdrtb.form.custom.TB03Form;
import org.openmrs.module.mdrtb.form.custom.TB03uForm;
import org.openmrs.module.mdrtb.reporting.custom.BasisForDiagnosis;
import org.openmrs.module.mdrtb.reporting.custom.EndOfTreatmentData;
import org.openmrs.module.mdrtb.reporting.custom.TB03Util;

/**
 * End of Treatment report: the back page of the TB03 (DOTS) and TB03u (MDR-TB) register. The
 * patients are the same as in the TB03 report (TB03ExportController) or the TB03u report
 * (TB03uController)
 */
public class EndOfTreatmentController {
	
	/** Rows for the TB03 (DOTS) register patients, sorted by registration number */
	public static List<EndOfTreatmentData> getDotsEndOfTreatmentPatientSet(Integer year, Integer quarter, Integer month,
	        Integer month2, List<Location> locList) {
		List<TB03Form> tb03List = Context.getService(MdrtbService.class).getTB03FormsFilled(locList, year, quarter, month,
		    month2);
		List<EndOfTreatmentData> patientSet = new ArrayList<>();
		for (TB03Form tf : tb03List) {
			Patient patient = tf.getPatient();
			if (patient == null || patient.getVoided()) {
				continue;
			}
			// Form 89 belongs to the same DOTS program as the TB03
			EndOfTreatmentData row = newRow(patient, tf.getPatientProgramId(), tf.getEncounterDatetime(),
			    tf.getLocation(), tf.getTreatmentOutcome(), tf.getTreatmentOutcomeDate(), tf.getAnatomicalSite(),
			    tf.getPatientProgramId(), false);
			row.setIdentifier(TB03Util.getRegistrationNumber(tf));
			patientSet.add(row);
		}
		Collections.sort(patientSet);
		return patientSet;
	}
	
	/** Rows for the TB03u (MDR-TB) register patients, sorted by registration number */
	public static List<EndOfTreatmentData> getMdrEndOfTreatmentPatientSet(Integer year, Integer quarter, Integer month,
	        Integer month2, List<Location> locList) {
		List<TB03uForm> tb03uList = Context.getService(MdrtbService.class).getTB03uFormsFilled(locList, year, quarter,
		    month, month2);
		List<EndOfTreatmentData> patientSet = new ArrayList<>();
		for (TB03uForm tf : tb03uList) {
			Patient patient = tf.getPatient();
			if (patient == null || patient.getVoided()) {
				continue;
			}
			// PTB/EPTB from the TB03u itself (as the TB03u report shows it). The basis for diagnosis comes
			// from the MDR-TB program's own lab tests; Form 89 (its fallback) exists only in the DOTS
			// program, so it is read from the DOTS program of the TB03 linked to this TB03u
			TB03Form tb03 = tf.getTb03();
			Integer dotsProgramId = tb03 == null ? null : tb03.getPatientProgramId();
			EndOfTreatmentData row = newRow(patient, tf.getPatientProgramId(), tf.getEncounterDatetime(),
			    tf.getLocation(), tf.getTreatmentOutcome(), tf.getTreatmentOutcomeDate(), tf.getAnatomicalSite(),
			    dotsProgramId, true);
			row.setIdentifier(TB03Util.getRegistrationNumber(tf));
			patientSet.add(row);
		}
		Collections.sort(patientSet);
		return patientSet;
	}
	
	/**
	 * One report row: the patient columns from the TB03 / TB03u form, and the End of Treatment
	 * columns from the End of Treatment form of the same patient program (if any).
	 * <p>
	 * anatomicalSite: PTB/EPTB, shown by its short name as in the TB03 report.
	 * <p>
	 * Basis for diagnosis: from the lab results of this patient program ({@link BasisForDiagnosis};
	 * mdrtb tells an MDR-TB program from a DOTS one). Only when the program has no lab result at
	 * all, Form 89 "Clinical Diagnosis" of form89ProgramId (a DOTS program) is shown instead:
	 * LOCATION OF PTB, or LOCATION OF EPTB when there is no PTB value; without that too,
	 * "Clinically diagnosed".
	 */
	private static EndOfTreatmentData newRow(Patient patient, Integer patientProgramId, Date registrationDate,
	        Location registrationLocation, Concept treatmentOutcome, Date treatmentOutcomeDate, Concept anatomicalSite,
	        Integer form89ProgramId, boolean mdrtb) {
		SimpleDateFormat sdf = new SimpleDateFormat(MdrtbConstants.DATE_FORMAT_REPORT);
		EndOfTreatmentData row = new EndOfTreatmentData();
		row.setPatient(patient);
		if (registrationDate != null) {
			row.setRegistrationDate(sdf.format(registrationDate));
		}
		row.setRegistrationLocation(registrationLocation);
		if (patient.getBirthdate() != null) {
			row.setDateOfBirth(sdf.format(patient.getBirthdate()));
		}
		if (treatmentOutcome != null) {
			row.setTreatmentOutcome(treatmentOutcome.getName(Context.getLocale()).getName());
		}
		if (treatmentOutcomeDate != null) {
			row.setTreatmentOutcomeDate(sdf.format(treatmentOutcomeDate));
		}
		if (anatomicalSite != null) {
			ConceptName siteName = anatomicalSite.getShortestName(Context.getLocale(), false);
			if (siteName == null) {
				siteName = anatomicalSite.getName(Context.getLocale());
			}
			row.setSiteOfDisease(siteName.getName());
		}
		row.setDiagnosisKey(BasisForDiagnosis.forProgram(patientProgramId).getMessageKey(mdrtb));
		if (row.getDiagnosisKey() == null && form89ProgramId != null) {
			// Normally one Form 89 per program; if there are more, the latest one counts
			Form89 latestForm89 = null;
			for (Form89 form89 : Context.getService(MdrtbService.class).getForm89FormsForProgram(patient, form89ProgramId)) {
				if (latestForm89 == null || form89.getEncounterDatetime().after(latestForm89.getEncounterDatetime())) {
					latestForm89 = form89;
				}
			}
			if (latestForm89 != null) {
				Concept diagnosis = latestForm89.getPtbLocation();
				if (diagnosis == null) {
					diagnosis = latestForm89.getEptbLocation();
				}
				if (diagnosis != null) {
					row.setDiagnosis(diagnosis.getName(Context.getLocale()).getName());
				}
			}
		}
		if (row.getDiagnosisKey() == null && row.getDiagnosis() == null) {
			row.setDiagnosisKey(BasisForDiagnosis.CLINICAL);
		}
		// Only one End of Treatment form is allowed per patient program
		// (MdrtbFormServiceImpl.processEndOfTreatmentForm)
		EndOfTreatmentForm endOfTreatmentForm = null;
		if (patientProgramId != null) {
			List<EndOfTreatmentForm> forms = Context.getService(MdrtbService.class).getEndOfTreatmentFormsForProgram(
			    patient, patientProgramId);
			if (!forms.isEmpty()) {
				endOfTreatmentForm = forms.get(0);
			}
		}
		row.fillEndOfTreatmentColumns(endOfTreatmentForm);
		return row;
	}
}
