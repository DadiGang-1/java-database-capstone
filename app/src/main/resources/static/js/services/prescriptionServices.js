// prescriptionServices.js
import { API_BASE_URL } from '../config/config.js'

const PRESCRITION_API = API_BASE_URL + "/prescription"
export async function savePrescription(prescription, token) {
  try {
    const response = await fetch(`${PRESCRITION_API}/${token}`, {
      method: "POST",
      headers: {
        "Content-type": "application/json"
      },
      body: JSON.stringify(prescription)
    });
    const result = await response.json();
    if (!response.ok) {
      return {
        success: false,
        message: result.error || result.message || "Failed to save prescription"
      };
    }
    return { success: true, message: result.message || "Prescription saved" };
  }
  catch (error) {
    console.error("Error :: savePrescription :: ", error)
    return { success: false, message: error.message || "Failed to save prescription" }
  }
}

export async function getPrescription(appointmentId, token) {
  try {
    const response = await fetch(`${PRESCRITION_API}/${appointmentId}/${token}`, {
      method: "GET",
      headers: {
        "Content-Type": "application/json"
      }
    });

    if (!response.ok) {
      const errorData = await response.json();
      console.error("Failed to fetch prescription:", errorData);
      throw new Error(errorData.error || errorData.message || "Unable to fetch prescription");
    }

    const result = await response.json();
    console.log(result)
    console.log(result)
    return result; // This should be your prescription object
  } catch (error) {
    console.error("Error :: getPrescription ::", error);
    throw error;
  }
}
