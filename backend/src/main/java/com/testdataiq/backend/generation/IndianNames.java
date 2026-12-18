package com.testdataiq.backend.generation;

import java.util.List;
import java.util.Random;

/**
 * Curated pool of fictional-style Indian first and last names for readable customer names.
 * Selection uses only the {@link Random} passed in, so output stays deterministic for a seed.
 */
final class IndianNames {

    static final List<String> FIRST_NAMES = List.of(
            "Aarav", "Aakash", "Aditi", "Anjali", "Ananya", "Arjun", "Divya", "Gayatri", "Harish", "Ishaan",
            "Isha", "Kavya", "Kiran", "Lakshmi", "Manoj", "Meera", "Mohit", "Neha", "Nikhil", "Nisha",
            "Pooja", "Priya", "Radhika", "Ritu", "Rohan", "Rahul", "Sanjay", "Shreya", "Siddharth", "Sneha",
            "Sunita", "Suresh", "Tanvi", "Tarun", "Varun", "Vikram", "Vivek", "Deepa", "Anil", "Kriti");

    static final List<String> LAST_NAMES = List.of(
            "Agarwal", "Bhat", "Banerjee", "Bose", "Chatterjee", "Chopra", "Das", "Desai", "Fernandes", "Gupta",
            "Iyer", "Joshi", "Kapoor", "Krishnan", "Kulkarni", "Malhotra", "Mehta", "Menon", "Naidu", "Nair",
            "Patel", "Pillai", "Rao", "Reddy", "Shah", "Sharma", "Singh", "Thomas", "Verma", "Yadav");

    private IndianNames() {
    }

    /** A lower-case "first.last" email local part drawn from the pool, for example "aarav.mehta". */
    static String randomLocalPart(Random rng) {
        return FIRST_NAMES.get(rng.nextInt(FIRST_NAMES.size())).toLowerCase(java.util.Locale.ROOT)
                + "." + LAST_NAMES.get(rng.nextInt(LAST_NAMES.size())).toLowerCase(java.util.Locale.ROOT);
    }

    /** A "First Last" name drawn from the pool. */
    static String random(Random rng) {
        return FIRST_NAMES.get(rng.nextInt(FIRST_NAMES.size()))
                + " " + LAST_NAMES.get(rng.nextInt(LAST_NAMES.size()));
    }
}
