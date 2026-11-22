package com.hkust.marketplace;

import static com.hkust.marketplace.Database.*;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

/** The sole application API: every protected operation verifies session, role and ownership. */
public final class MarketplaceService implements AutoCloseable {
  public static final List<String> CATEGORIES =
      List.of(
          "Books",
          "Electronics",
          "Furniture",
          "Clothing",
          "Sports",
          "Stationery",
          "Household",
          "Other");
  public static final List<String> LOCATIONS =
      List.of(
          "Academic Concourse",
          "Library",
          "Atrium",
          "LG7",
          "Hall I",
          "Hall II",
          "Hall III",
          "Hall IV",
          "Hall V",
          "Hall VI",
          "Hall VII",
          "Hall VIII",
          "Hall IX",
          "Jockey Club Hall",
          "Off-campus");
  public static final List<String> CONDITIONS = List.of("NEW", "LIKE_NEW", "USED", "FOR_PARTS");
  public static final List<String> LISTING_TYPES = List.of("SELL", "LEND", "GIVEAWAY");
  private static final Gson JSON = new Gson();
  private final Database db;
  private final Clock clock;
  private final long minBorrow;
  private ScheduledExecutorService worker;

  /**
   * An opaque session handle whose role and validity are always checked in the database.
   *
   * @param token the unpredictable authentication token
   */
  public record Session(String token) {}

  /**
   * Editable listing content supplied to the validated save operation.
   *
   * @param title the item name
   * @param category the primary category
   * @param secondary the optional distinct second category
   * @param type SELL, LEND or GIVEAWAY
   * @param condition the predefined item condition
   * @param description the seller-reviewed item description
   * @param price the sale amount in integer HKD cents
   * @param duration the maximum lending duration in seconds
   * @param location the predefined meet-up location
   * @param photos ordered Base64 JPG/PNG contents, with the cover first
   */
  public record ListingInput(
      String title,
      String category,
      String secondary,
      String type,
      String condition,
      String description,
      long price,
      long duration,
      String location,
      List<String> photos) {}

  /**
   * Proposed or accepted monetary and borrowing terms.
   *
   * @param price the sale amount in integer HKD cents
   * @param start the proposed borrowing start as epoch seconds
   * @param end the proposed borrowing end as epoch seconds
   */
  public record Terms(long price, long start, long end) {}

  /**
   * Open the persisted marketplace and seed its administrator if needed.
   *
   * @param path the SQLite database file
   * @param testMode whether to allow the five-second demonstration borrowing minimum
   */
  public MarketplaceService(Path path, boolean testMode) {
    this(path, Clock.systemUTC(), testMode);
  }

  MarketplaceService(Path path, Clock clock, boolean testMode) {
    this.db = new Database(path);
    this.clock = clock;
    this.minBorrow = testMode ? 5 : 7200;
    seedAdmin();
  }

  private long now() {
    return clock.instant().getEpochSecond();
  }

  /**
   * Return the configured lower borrowing-duration bound.
   *
   * @return five seconds in test mode or two hours in normal mode
   */
  public long minimumBorrowSeconds() {
    return minBorrow;
  }

  /**
   * Return the minimum maximum-lending period a seller may publish.
   *
   * <pre>
   * Args:
   * - None. Publication must allow at least the configured minimum borrowing time.
   *
   * Returns:
   * - Five seconds in test mode or two hours in normal mode.
   * </pre>
   */
  public long minimumLendingSeconds() {
    return minBorrow;
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalArgumentException(message);
  }

  private static String text(String value, int max, String name) {
    require(
        value != null && !value.isBlank() && value.length() <= max,
        name + " is required (maximum " + max + " characters).");
    return value.strip();
  }

  private static boolean open(Row r) {
    return List.of("PENDING", "COUNTERED").contains(r.text("status"));
  }

  private Row user(Connection c, Session s, String... roles) throws Exception {
    require(s != null, "Please log in.");
    Row u =
        one(
            c,
            "SELECT u.* FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token=? AND s.expires_at>? AND u.status='ACTIVE'",
            s.token(),
            now());
    require(
        roles.length == 0 || Arrays.asList(roles).contains(u.text("role")),
        "This role cannot perform that action.");
    return u;
  }

  private Row listing(Connection c, long id) throws Exception {
    return one(
        c,
        "SELECT l.*,u.full_name seller,u.username seller_username,u.status seller_status,u.verified,u.bio,COALESCE((SELECT round(avg(score),2) FROM reviews WHERE seller_id=l.seller_id AND hidden=0),0) rating FROM listings l JOIN users u ON u.id=l.seller_id WHERE l.id=?",
        id);
  }

  private boolean publicListing(Row l) {
    return l.get("deleted_at") == null
        && l.is("seller_status", "ACTIVE")
        && List.of("LIVE", "RESERVED", "SOLD", "LENT", "GIVEN").contains(l.text("status"));
  }

  private void accessible(Connection c, Row u, Row l) throws Exception {
    if (u.is("role", "ADMIN")
        || (u.is("role", "SELLER") && u.number("id") == l.number("seller_id"))) return;
    require(u.is("role", "BUYER"), "Listing access denied.");
    require(
        publicListing(l)
            || scalar(
                    c,
                    "SELECT count(*) FROM requests WHERE buyer_id=? AND listing_id=?",
                    u.number("id"),
                    l.number("id"))
                > 0
            || scalar(
                    c,
                    "SELECT count(*) FROM favourites WHERE user_id=? AND listing_id=?",
                    u.number("id"),
                    l.number("id"))
                > 0
            || scalar(
                    c,
                    "SELECT count(*) FROM threads WHERE buyer_id=? AND listing_id=?",
                    u.number("id"),
                    l.number("id"))
                > 0,
        "Listing is private or unavailable.");
  }

  private void available(Row l) {
    require(
        l.is("status", "LIVE") && l.get("deleted_at") == null && l.is("seller_status", "ACTIVE"),
        "Listing is no longer available.");
  }

  private void notify(
      Connection c, long uid, String category, String message, long ref, boolean urgent)
      throws Exception {
    execute(
        c,
        "INSERT INTO notifications(user_id,category,message,ref_id,urgent,created_at) VALUES(?,?,?,?,?,?)",
        uid,
        category,
        message,
        ref,
        urgent ? 1 : 0,
        now());
  }

  private void admins(Connection c, String category, String message, long ref, boolean urgent)
      throws Exception {
    for (Row r : query(c, "SELECT id FROM users WHERE role='ADMIN' AND status='ACTIVE'"))
      notify(c, r.number("id"), category, message, ref, urgent);
  }

  private void audit(Connection c, long actor, String action, long subject, String detail)
      throws Exception {
    execute(
        c,
        "INSERT INTO audit(actor_id,action,subject_id,details,created_at) VALUES(?,?,?,?,?)",
        actor,
        action,
        subject,
        detail,
        now());
  }

  private void seedAdmin() {
    db.transaction(
        c -> {
          if (scalar(c, "SELECT count(*) FROM users WHERE role='ADMIN'") == 0) {
            long administrator =
                addUser(c, "admin@ust.hk", "Administrator", "AdminDemo!2026", "ADMIN", "", "", "");
            execute(c, "UPDATE users SET admin_level='SUPER_ADMIN' WHERE id=?", administrator);
          }
          return null;
        });
  }

  private long addUser(
      Connection c,
      String username,
      String fullName,
      String password,
      String role,
      String residence,
      String bio,
      String location)
      throws Exception {
    username = text(username, 80, "Username");
    require(
        username.matches("[A-Za-z0-9@._-]{3,80}"),
        "Username must be 3-80 ASCII letters, digits, @ . _ or -.");
    fullName = text(fullName, 120, "Full name");
    Passwords.validate(password);
    require(
        scalar(c, "SELECT count(*) FROM users WHERE username=?", username) == 0,
        "Username already exists across account types.");
    return insert(
        c,
        "INSERT INTO users(username,password_hash,full_name,role,residence,bio,location,created_at) VALUES(?,?,?,?,?,?,?,?)",
        username,
        Passwords.hash(password),
        fullName,
        role,
        residence,
        bio,
        location,
        now());
  }

  /**
   * Register a buyer or seller with a globally unique username and a salted password hash.
   *
   * @param username the case-insensitive account name
   * @param name the required full name
   * @param password the password meeting the documented strength rules
   * @param confirm the matching password confirmation
   * @param role BUYER or SELLER; public administrator registration is forbidden
   * @param residence the optional buyer residence or hall; ignored for sellers
   * @param bio the optional seller biography; ignored for buyers
   * @param location the optional seller preferred meet-up locations; ignored for buyers
   * @return the created account ID
   * @throws IllegalArgumentException if required data, uniqueness or credentials are invalid
   */
  public long register(
      String username,
      String name,
      String password,
      String confirm,
      String role,
      String residence,
      String bio,
      String location) {
    require(
        List.of("BUYER", "SELLER").contains(role),
        "Public administrator registration is not allowed.");
    require(Objects.equals(password, confirm), "Passwords do not match.");
    return db.transaction(
        c ->
            addUser(
                c,
                username,
                name,
                password,
                role,
                role.equals("BUYER") ? residence : "",
                role.equals("SELLER") ? bio : "",
                role.equals("SELLER") ? location : ""));
  }

  /**
   * Authenticate an active account against its stored role and password hash.
   *
   * <pre>
   * Args:
   * - username: The globally unique, case-insensitive username.
   * - password: The supplied password, never persisted as plaintext.
   * - role: The selected portal role, checked against the database.
   *
   * Returns:
   * - An unpredictable, expiring session token for the authenticated account.
   * </pre>
   *
   * @param username the globally unique account name
   * @param password the supplied password
   * @param role the selected portal role
   * @return the active, expiring session handle
   * @throws IllegalArgumentException if credentials, account status or role do not match
   */
  public Session login(String username, String password, String role) {
    require(
        username != null && !username.isBlank() && password != null && role != null,
        "Invalid credentials, role or inactive account.");
    return db.transaction(
        c -> {
          List<Row> rows = query(c, "SELECT * FROM users WHERE username=?", username.strip());
          require(!rows.isEmpty(), "Invalid credentials, role or inactive account.");
          Row u = rows.getFirst();
          require(
              u.is("status", "ACTIVE")
                  && u.is("role", role)
                  && Passwords.matches(password, u.text("password_hash")),
              "Invalid credentials, role or inactive account.");
          String token = UUID.randomUUID().toString() + UUID.randomUUID();
          execute(c, "INSERT INTO sessions VALUES(?,?,?)", token, u.number("id"), now() + 28800);
          execute(c, "UPDATE users SET last_login=? WHERE id=?", now(), u.number("id"));
          return new Session(token);
        });
  }

  /**
   * Revoke the supplied session without affecting other accounts.
   *
   * @param s the session to revoke, or null when already signed out
   */
  public void logout(Session s) {
    if (s != null)
      db.transaction(
          c -> {
            execute(c, "DELETE FROM sessions WHERE token=?", s.token());
            return null;
          });
  }

  /**
   * Read the authenticated account's profile without exposing its password hash.
   *
   * @param s the active account session
   * @return the account profile projection
   */
  public Row profile(Session s) {
    return db.transaction(
        c -> {
          Row u = user(c, s);
          u.remove("password_hash");
          return u;
        });
  }

  /**
   * Re-authenticate and atomically save permitted profile fields or a new password.
   * Fields outside the current account's role are left unchanged.
   *
   * @param s the active account session
   * @param current the current password required to authorize any profile change
   * @param fullName the nonblank updated full name
   * @param residence the updated buyer residence or hall
   * @param bio the updated seller biography
   * @param location the updated seller preferred meet-up locations
   * @param avatar Base64 JPG/PNG contents, or an empty string to remove the picture
   * @param password the new password, or an empty string to retain the existing password
   * @param confirm the matching new-password confirmation
   * @throws IllegalArgumentException if re-authentication or field validation fails
   */
  public void updateProfile(
      Session s,
      String current,
      String fullName,
      String residence,
      String bio,
      String location,
      String avatar,
      String password,
      String confirm) {
    db.transaction(
        c -> {
          Row u = user(c, s);
          require(
              Passwords.matches(current, u.text("password_hash")),
              "Current password is incorrect.");
          text(fullName, 120, "Full name");
          require(
              bio.length() <= 2000 && residence.length() <= 200 && location.length() <= 500,
              "Profile fields are too long.");
          if (!avatar.isBlank()) Photos.validate(avatar);
          if (!password.isEmpty()) {
            require(password.equals(confirm), "Passwords do not match.");
            Passwords.validate(password);
          }
          execute(
              c,
              "UPDATE users SET full_name=?,residence=?,bio=?,location=?,avatar=? WHERE id=?",
              fullName.strip(),
              u.is("role", "BUYER") ? residence : u.text("residence"),
              u.is("role", "SELLER") ? bio : u.text("bio"),
              u.is("role", "SELLER") ? location : u.text("location"),
              avatar,
              u.number("id"));
          if (!password.isEmpty()) {
            execute(
                c,
                "UPDATE users SET password_hash=? WHERE id=?",
                Passwords.hash(password),
                u.number("id"));
            execute(c, "DELETE FROM sessions WHERE user_id=?", u.number("id"));
          }
          audit(c, u.number("id"), "PROFILE_UPDATED", u.number("id"), "Profile saved");
          return null;
        });
  }

  /**
   * Save or submit a validated listing while protecting existing transaction identities.
   *
   * <pre>
   * Args:
   * - session: The active seller or administrator session.
   * - id: Existing listing ID, or zero for a new listing.
   * - sellerId: Actual seller for a new administrative submission.
   * - input: Editable content and ordered photos (first photo is the cover).
   * - submit: Whether to submit a draft for moderation.
   * - revision: Version observed by the editor, preventing stale overwrites.
   *
   * Returns:
   * - The saved listing ID.
   * </pre>
   *
   * @param session the active seller or administrator session
   * @param id the existing listing ID, or zero to create a listing
   * @param sellerId the actual seller for a new administrator-created listing
   * @param input the editable content and ordered photo data
   * @param submit whether to submit a draft to the pending-review queue
   * @param revision the listing version observed by the editor
   * @return the persisted listing ID
   * @throws IllegalArgumentException if ownership, state, revision or content is invalid
   */
  public long saveListing(
      Session session, long id, long sellerId, ListingInput input, boolean submit, long revision) {
    return db.transaction(
        c -> {
          long owner = sellerId;
          Row u = user(c, session, "SELLER", "ADMIN");
          Row before = id == 0 ? new Row() : listing(c, id);
          if (id > 0) {
            require(before.number("revision") == revision, "Listing changed; reopen the editor.");
            require(
                u.is("role", "ADMIN") || before.number("seller_id") == u.number("id"),
                "Not your listing.");
            if (!u.is("role", "ADMIN"))
              require(
                  before.get("deleted_at") == null
                      && List.of("DRAFT", "PENDING", "LIVE").contains(before.text("status")),
                  "Only draft, pending or available live listings can be edited.");
            require(
                before.is("type", input.type()) || before.is("status", "DRAFT"),
                "Listing type is immutable after submission; only a draft can change type.");
            owner = before.number("seller_id");
          } else if (u.is("role", "SELLER")) owner = u.number("id");
          Row seller = one(c, "SELECT * FROM users WHERE id=? AND role='SELLER'", owner);
          if (id == 0) require(seller.is("status", "ACTIVE"), "Seller is inactive.");
          boolean draft = id == 0 ? !submit : before.is("status", "DRAFT") && !submit;
          validateListing(input, !draft);
          String status =
              draft
                  ? "DRAFT"
                  : id == 0 || before.is("status", "DRAFT") ? "PENDING" : before.text("status");
          if (id > 0 && before.is("status", "LIVE") && !u.is("role", "ADMIN")) {
            status = "PENDING";
            cancelRequests(c, id, "Listing changed and requires review.");
          }
          long result = id;
          if (id == 0)
            result =
                insert(
                    c,
                    "INSERT INTO listings(seller_id,title,category,secondary_category,type,item_condition,description,price_cents,duration_seconds,location,photos,status,created_at,updated_at,submitted_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    owner,
                    input.title(),
                    input.category(),
                    input.secondary(),
                    input.type(),
                    input.condition(),
                    input.description(),
                    input.price(),
                    input.duration(),
                    input.location(),
                    JSON.toJson(input.photos()),
                    status,
                    now(),
                    now(),
                    draft ? null : now());
          else
            execute(
                c,
                "UPDATE listings SET title=?,category=?,secondary_category=?,type=?,item_condition=?,description=?,price_cents=?,duration_seconds=?,location=?,photos=?,status=?,updated_at=?,submitted_at=CASE WHEN ?='PENDING' THEN ? ELSE submitted_at END,revision=revision+1 WHERE id=?",
                input.title(),
                input.category(),
                input.secondary(),
                input.type(),
                input.condition(),
                input.description(),
                input.price(),
                input.duration(),
                input.location(),
                JSON.toJson(input.photos()),
                status,
                now(),
                status,
                now(),
                id);
          version(c, u.number("id"), result, before);
          if (status.equals("PENDING") && !before.is("status", "PENDING"))
            admins(c, "LISTING_SUBMITTED", input.title() + " awaits review", result, false);
          return result;
        });
  }

  private void validateListing(ListingInput i, boolean full) {
    require(LISTING_TYPES.contains(i.type()), "Select listing type.");
    require(
        i.title().length() <= 160 && i.description().length() <= 5000,
        "Title/description too long.");
    require(i.photos().size() <= 6, "Maximum six photos.");
    i.photos().forEach(Photos::validate);
    if (!full) return;
    text(i.title(), 160, "Title");
    text(i.description(), 5000, "Description");
    require(CATEGORIES.contains(i.category()), "Invalid category.");
    require(
        i.secondary().isBlank()
            || CATEGORIES.contains(i.secondary()) && !i.secondary().equals(i.category()),
        "Secondary category must differ from primary.");
    require(
        CONDITIONS.contains(i.condition()) && LOCATIONS.contains(i.location()),
        "Select a valid condition and location.");
    if (i.type().equals("SELL"))
      require(i.price() >= 0 && i.price() <= 100_000_000, "Price must be HK$0 to HK$1,000,000.");
    if (i.type().equals("LEND"))
      require(
          i.duration() >= minimumLendingSeconds() && i.duration() <= 2592000,
          "Maximum lending duration must be at least "
              + minimumLendingSeconds()
              + " seconds and at most 30 days.");
    require(!i.photos().isEmpty(), "Add at least one JPG/PNG photo before submitting a listing.");
  }

  static ListingInput input(Row r) {
    return new ListingInput(
        r.text("title"),
        r.text("category"),
        r.text("secondary_category"),
        r.text("type"),
        r.text("item_condition"),
        r.text("description"),
        r.number("price_cents"),
        r.number("duration_seconds"),
        r.text("location"),
        photos(r));
  }

  public static List<String> photos(Row row) {
    return JSON.fromJson(
        row.text("photos").isBlank() ? "[]" : row.text("photos"),
        new TypeToken<List<String>>() {}.getType());
  }

  private void version(Connection c, long actor, long id, Row before) throws Exception {
    Row after = listing(c, id);
    Row old = new Row();
    old.putAll(before);
    old.put("photos", "[" + (before.isEmpty() ? 0 : photos(before).size()) + " photos]");
    after.put("photos", "[" + photos(after).size() + " photos]");
    execute(
        c,
        "INSERT INTO versions(listing_id,actor_id,before_json,after_json,created_at) VALUES(?,?,?,?,?)",
        id,
        actor,
        JSON.toJson(old),
        JSON.toJson(after),
        now());
  }

  /**
   * Read listings visible to the signed-in role before applying screen filters.
   *
   * <pre>
   * Args:
   * - s: The active account session.
   * - scope: The requested view, such as pending submissions, favourites or following.
   *
   * Returns:
   * - Listing projections scoped to the role; sellers only see their own nondeleted records.
   * </pre>
   */
  public List<Row> listings(Session s, String scope) {
    return listings(s, scope, null);
  }

  enum ListingSearchField {
    TITLE_OR_SELLER,
    TITLE,
    SELLER
  }

  record BrowseFilters(
      ListingSearchField field,
      String term,
      String category,
      String type,
      String condition,
      String location,
      Long minPrice,
      Long maxPrice) {
    BrowseFilters {
      term = term.strip().toLowerCase(Locale.ROOT);
      require(
          (minPrice == null || minPrice >= 0)
              && (maxPrice == null || maxPrice >= 0 && (minPrice == null || maxPrice >= minPrice)),
          "Invalid price range.");
    }

    boolean matches(Row listing) {
      String title = listing.text("title").toLowerCase(Locale.ROOT);
      String seller =
          (listing.text("seller") + " " + listing.text("seller_username")).toLowerCase(Locale.ROOT);
      boolean searchMatches =
          switch (field) {
            case TITLE_OR_SELLER -> title.contains(term) || seller.contains(term);
            case TITLE -> title.contains(term);
            case SELLER -> seller.contains(term);
          };
      return searchMatches
          && (category == null
              || listing.is("category", category)
              || listing.is("secondary_category", category))
          && (type == null || listing.is("type", type))
          && (condition == null || listing.is("item_condition", condition))
          && (location == null || listing.is("location", location))
          && ((minPrice == null && maxPrice == null)
              || listing.is("type", "SELL")
                  && (minPrice == null || listing.number("price_cents") >= minPrice)
                  && (maxPrice == null || listing.number("price_cents") <= maxPrice));
    }
  }

  /**
   * Search the buyer's accessible listing scope and apply each selected filter.
   *
   * <pre>
   * Args:
   * - session: The authenticated buyer session.
   * - scope: A listing feed, such as the marketplace, favourites or following.
   * - filters: The selected fields and optional price bounds, in HKD cents.
   *
   * Returns:
   * - Matching listings in feed order. Price bounds match only sale listings.
   * </pre>
   */
  List<Row> browseListings(Session session, String scope, BrowseFilters filters) {
    return listings(session, scope, Objects.requireNonNull(filters));
  }

  private List<Row> listings(Session s, String scope, BrowseFilters filters) {
    return db.transaction(
        c -> {
          Row u = filters == null ? user(c, s) : user(c, s, "BUYER");
          String sql =
              "SELECT l.*,u.full_name seller,u.username seller_username,u.status seller_status,u.verified,COALESCE((SELECT round(avg(score),2) FROM reviews WHERE seller_id=l.seller_id AND hidden=0),0) rating,(SELECT count(*) FROM requests WHERE listing_id=l.id) popularity FROM listings l JOIN users u ON u.id=l.seller_id";
          List<Row> all = query(c, sql + " ORDER BY popularity DESC,l.created_at DESC");
          List<Row> result = new ArrayList<>();
          for (Row l : all) {
            if (filters != null && !filters.matches(l)) continue;
            boolean include;
            if (u.is("role", "ADMIN"))
              include = !scope.equals("pending") || l.is("status", "PENDING");
            else if (u.is("role", "SELLER"))
              include = l.number("seller_id") == u.number("id") && l.get("deleted_at") == null;
            else if (scope.equals("favourites"))
              include =
                  scalar(
                          c,
                          "SELECT count(*) FROM favourites WHERE user_id=? AND listing_id=?",
                          u.number("id"),
                          l.number("id"))
                      > 0;
            else
              include =
                  publicListing(l)
                      && (!scope.equals("following")
                          || scalar(
                                  c,
                                  "SELECT count(*) FROM follows WHERE user_id=? AND seller_id=?",
                                  u.number("id"),
                                  l.number("seller_id"))
                              > 0)
                      && (!scope.equals("bookmarks")
                          || scalar(
                                  c,
                                  "SELECT count(*) FROM bookmarks WHERE user_id=? AND category IN (?,?)",
                                  u.number("id"),
                                  l.text("category"),
                                  l.text("secondary_category"))
                              > 0);
            if (include) {
              result.add(l);
            }
          }
          if (u.is("role", "SELLER"))
            result.sort(Comparator.comparing((Row row) -> !row.is("status", "PENDING")));
          return result;
        });
  }

  /**
   * Read an authorized listing and count an actual buyer detail visit.
   *
   * <pre>
   * Args:
   * - s: The active account session.
   * - id: The listing to inspect.
   * - opened: True for a full buyer detail visit; false for a preview or internal read.
   *
   * Returns:
   * - The listing, including its current seller rating and view count.
   * </pre>
   */
  public Row detail(Session s, long id, boolean opened) {
    return db.transaction(
        c -> {
          Row u = user(c, s), l = listing(c, id);
          accessible(c, u, l);
          if (opened && u.is("role", "BUYER")) {
            execute(c, "UPDATE listings SET view_count=view_count+1 WHERE id=?", id);
            execute(
                c,
                "INSERT INTO views(listing_id,buyer_id,created_at) VALUES(?,?,?)",
                id,
                u.number("id"),
                now());
            l.put("view_count", l.number("view_count") + 1);
          }
          return l;
        });
  }

  /**
   * Read the stored history of a listing for administrator inspection.
   *
   * <pre>
   * Args:
   * - s: The active administrator session.
   * - id: The listing whose history is requested.
   *
   * Returns:
   * - Version records from newest to oldest, including before and after values.
   * </pre>
   */
  public List<Row> versions(Session s, long id) {
    return db.transaction(
        c -> {
          user(c, s, "ADMIN");
          return query(c, "SELECT * FROM versions WHERE listing_id=? ORDER BY id DESC", id);
        });
  }

  /**
   * Approve or reject an unchanged pending submission and notify the affected users.
   *
   * @param s the active administrator session
   * @param id the pending listing ID
   * @param approve true to approve, or false to reject
   * @param reason the required written reason for rejection
   * @param revision the submission version the administrator reviewed
   * @throws IllegalArgumentException if authorization, pending state or validation fails
   */
  public void moderate(Session s, long id, boolean approve, String reason, long revision) {
    db.transaction(
        c -> {
          Row u = user(c, s, "ADMIN"), l = listing(c, id);
          require(
              l.is("status", "PENDING") && l.number("revision") == revision,
              "Submission changed or is no longer pending.");
          if (approve) {
            validateListing(input(l), true);
            require(
                l.is("seller_status", "ACTIVE") && l.get("deleted_at") == null,
                "Seller/listing unavailable.");
          } else text(reason, 1000, "Rejection reason");
          execute(
              c,
              "UPDATE listings SET status=?,reason=?,posted_at=CASE WHEN ?=1 THEN coalesce(posted_at,?) ELSE posted_at END,revision=revision+1,updated_at=? WHERE id=?",
              approve ? "LIVE" : "REJECTED",
              approve ? "" : reason,
              approve ? 1 : 0,
              now(),
              now(),
              id);
          notify(
              c,
              l.number("seller_id"),
              approve ? "LISTING_APPROVED" : "LISTING_REJECTED",
              l.text("title") + ": " + (approve ? "approved" : reason),
              id,
              !approve);
          if (approve && l.get("posted_at") == null)
            for (Row f :
                query(c, "SELECT user_id FROM follows WHERE seller_id=?", l.number("seller_id")))
              notify(
                  c,
                  f.number("user_id"),
                  "FOLLOWED_SELLER_LISTING",
                  l.text("seller") + " posted " + l.text("title"),
                  id,
                  false);
          version(c, u.number("id"), id, l);
          audit(c, u.number("id"), approve ? "APPROVE" : "REJECT", id, reason);
          return null;
        });
  }

  public void removeListing(Session s, long id, String reason, boolean deleted) {
    db.transaction(
        c -> {
          Row u = user(c, s, "SELLER", "ADMIN"), l = listing(c, id);
          if (u.is("role", "SELLER"))
            require(
                l.number("seller_id") == u.number("id")
                    && l.get("deleted_at") == null
                    && List.of("DRAFT", "PENDING", "LIVE").contains(l.text("status")),
                "Listing cannot be deleted in its current state.");
          remove(c, u.number("id"), l, text(reason, 1000, "Removal reason"), deleted);
          return null;
        });
  }

  private void remove(Connection c, long actor, Row l, String reason, boolean deleted)
      throws Exception {
    execute(
        c,
        "UPDATE listings SET status='REMOVED',reason=?,deleted_at=CASE WHEN ?=1 THEN ? ELSE deleted_at END,revision=revision+1,updated_at=? WHERE id=?",
        reason,
        deleted ? 1 : 0,
        now(),
        now(),
        l.number("id"));
    cancelRequests(c, l.number("id"), reason);
    notify(
        c,
        l.number("seller_id"),
        "LISTING_REMOVED",
        l.text("title") + ": " + reason,
        l.number("id"),
        true);
    version(c, actor, l.number("id"), l);
    audit(c, actor, "REMOVE_LISTING", l.number("id"), reason);
  }

  private void cancelRequests(Connection c, long listingId, String reason) throws Exception {
    for (Row r :
        query(
            c,
            "SELECT * FROM requests WHERE listing_id=? AND status IN ('PENDING','COUNTERED')",
            listingId)) {
      execute(
          c,
          "UPDATE requests SET status='CANCELLED',revision=revision+1,updated_at=? WHERE id=?",
          now(),
          r.number("id"));
      notify(c, r.number("buyer_id"), "LISTING_REMOVED", reason, listingId, true);
    }
  }

  private void terms(Connection c, Row l, long buyer, Terms t, boolean acceptance)
      throws Exception {
    require(
        one(c, "SELECT status FROM users WHERE id=?", buyer).is("status", "ACTIVE"),
        "Buyer is inactive.");
    if (l.is("type", "SELL")) {
      require(t.price() >= 0 && t.price() <= 100_000_000, "Price must be HK$0 to HK$1,000,000.");
      if (!acceptance)
        require(
            scalar(
                    c,
                    "SELECT count(*) FROM requests WHERE buyer_id=? AND type='SELL' AND status IN ('PENDING','COUNTERED')",
                    buyer)
                < 5,
            "Maximum five open sale offers.");
    }
    if (l.is("type", "LEND")) {
      require(
          t.start() >= now() && t.end() > t.start(),
          "Borrow start must be in the future and before end.");
      long duration = t.end() - t.start();
      require(
          duration >= minBorrow && duration <= 2592000 && duration <= l.number("duration_seconds"),
          "Borrow duration must be "
              + minBorrow
              + " seconds to 30 days, within the listing limit.");
      require(
          scalar(
                  c,
                  "SELECT count(*) FROM deals WHERE buyer_id=? AND type='BORROWED' AND status='ACTIVE'",
                  buyer)
              < 5,
          "Maximum five active borrows.");
    }
  }

  /**
   * Submit a proposal and reserve a giveaway atomically, including its chat snapshot.
   *
   * <pre>
   * Args:
   * - s: Authenticated buyer session.
   * - listingId: Accessible available listing.
   * - t: Proposed sale price or borrowing dates.
   * - key: Caller-generated retry key reused for the same submission.
   *
   * Returns:
   * - The request ID, including on an idempotent retry.
   * </pre>
   *
   * @param s the active buyer session
   * @param listingId the available listing ID
   * @param t the proposed price or borrowing dates
   * @param key the caller's stable retry key for this submission
   * @return the unique request ID, including when a retry is recognized
   * @throws IllegalArgumentException if availability, terms or quotas are invalid
   */
  public long propose(Session s, long listingId, Terms t, String key) {
    return db.transaction(
        c -> {
          Row u = user(c, s, "BUYER");
          text(key, 200, "Operation key");
          String op = "proposal:" + key;
          List<Row> previous =
              query(
                  c,
                  "SELECT result_id FROM operations WHERE user_id=? AND operation_key=?",
                  u.number("id"),
                  op);
          if (!previous.isEmpty()) return previous.getFirst().number("result_id");
          Row l = listing(c, listingId);
          available(l);
          terms(c, l, u.number("id"), t, false);
          require(
              scalar(
                      c,
                      "SELECT count(*) FROM requests WHERE listing_id=? AND buyer_id=? AND status IN ('PENDING','COUNTERED')",
                      listingId,
                      u.number("id"))
                  == 0,
              "An open request already exists for this item.");
          long id =
              insert(
                  c,
                  "INSERT INTO requests(listing_id,buyer_id,type,price_cents,start_at,end_at,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?)",
                  listingId,
                  u.number("id"),
                  l.text("type"),
                  l.is("type", "SELL") ? t.price() : 0,
                  l.is("type", "LEND") ? t.start() : 0,
                  l.is("type", "LEND") ? t.end() : 0,
                  now(),
                  now());
          if (l.is("type", "GIVEAWAY"))
            execute(
                c,
                "UPDATE listings SET status='RESERVED',revision=revision+1 WHERE id=?",
                listingId);
          long thread = ensureThread(c, l, u.number("id"));
          message(
              c,
              thread,
              u.number("id"),
              "FORMAL_OFFER",
              proposalText(l.text("type"), t),
              "request:" + id);
          notify(
              c,
              l.number("seller_id"),
              "NEW_REQUEST",
              "New request for " + l.text("title"),
              listingId,
              false);
          execute(c, "INSERT INTO operations VALUES(?,?,?)", u.number("id"), op, id);
          return id;
        });
  }

  private String proposalText(String type, Terms t) {
    return type.equals("SELL")
        ? "Formal price: HK$" + money(t.price())
        : type.equals("LEND")
            ? "Formal borrow: " + MessagePresentation.borrowingPeriod(t.start(), t.end())
            : "Giveaway claim";
  }

  public static String money(long cents) {
    return java.math.BigDecimal.valueOf(cents, 2).toPlainString();
  }

  /**
   * Read visible requests after catching up expired borrowing proposals.
   *
   * <pre>
   * Args:
   * - s: An active account session, checked before maintenance can change request state.
   *
   * Returns:
   * - The account's request history, including retained automatically rejected requests.
   * </pre>
   */
  public List<Row> requests(Session s) {
    return db.transaction(
        c -> {
          Row u = user(c, s);
          rejectExpiredBorrowRequests(c);
          return query(
              c,
              "SELECT r.*,l.title,l.category,l.location,l.seller_id,b.username buyer,se.username seller FROM requests r JOIN listings l ON l.id=r.listing_id JOIN users b ON b.id=r.buyer_id JOIN users se ON se.id=l.seller_id WHERE "
                  + (u.is("role", "ADMIN")
                      ? "1=1"
                      : u.is("role", "SELLER") ? "l.seller_id=?" : "r.buyer_id=?")
                  + " ORDER BY r.id DESC",
              u.is("role", "ADMIN") ? new Object[] {} : new Object[] {u.number("id")});
        });
  }

  /**
   * Replace an owned open request's terms unless its proposed borrowing end has expired.
   *
   * <pre>
   * Args:
   * - s: The owning seller's active session.
   * - id: The request being countered.
   * - t: The replacement terms, validated against the listing and buyer's limits.
   * - revision: The exact request version shown to the seller.
   *
   * Returns:
   * - No value; expiry is committed before an expired-action refusal is reported.
   * </pre>
   */
  public void counter(Session s, long id, Terms t, long revision) {
    boolean applied =
        db.transaction(
            c -> {
              Row u = user(c, s, "SELLER"),
                  r = one(c, "SELECT * FROM requests WHERE id=?", id),
                  l = listing(c, r.number("listing_id"));
              require(l.number("seller_id") == u.number("id"), "Request access denied.");
              if (rejectExpiredBorrowRequest(c, r, l)) return false;
              require(
                  open(r) && r.number("revision") == revision, "Request is stale or not yours.");
              require(!r.is("type", "GIVEAWAY"), "Giveaways cannot be countered.");
              available(l);
              terms(c, l, r.number("buyer_id"), t, true);
              execute(
                  c,
                  "UPDATE requests SET status='COUNTERED',price_cents=?,start_at=?,end_at=?,revision=revision+1,updated_at=? WHERE id=?",
                  l.is("type", "SELL") ? t.price() : 0,
                  l.is("type", "LEND") ? t.start() : 0,
                  l.is("type", "LEND") ? t.end() : 0,
                  now(),
                  id);
              message(
                  c,
                  ensureThread(c, l, r.number("buyer_id")),
                  u.number("id"),
                  "FORMAL_OFFER",
                  "Counter: " + proposalText(l.text("type"), t),
                  "counter:" + id + ":" + (revision + 1));
              notify(
                  c,
                  r.number("buyer_id"),
                  "OFFER_UPDATE",
                  "Counter for " + l.text("title"),
                  l.number("id"),
                  false);
              return true;
            });
    require(
        applied,
        "This borrowing request was automatically rejected because its proposed end time has passed.");
  }

  /**
   * Accept only the terms the caller actually reviewed, resolving competing requests.
   *
   * <pre>
   * Args:
   * - s: Seller accepting original terms, or buyer accepting a seller counter.
   * - id: Request to accept.
   * - revision: Exact request version shown in the confirmation dialog.
   *
   * Returns:
   * - The unique deal created from this request.
   * </pre>
   *
   * @param s the seller accepting original terms, or buyer accepting a seller counter
   * @param id the source request ID
   * @param revision the exact version reviewed in the confirmation
   * @return the unique deal ID created from the accepted request
   * @throws IllegalArgumentException if ownership, request state, terms or quotas changed
   */
  public long accept(Session s, long id, long revision) {
    long accepted =
        db.transaction(
            c -> {
              Row u = user(c, s, "SELLER", "BUYER"),
                  r = one(c, "SELECT * FROM requests WHERE id=?", id),
                  l = listing(c, r.number("listing_id"));
              boolean seller = u.is("role", "SELLER");
              require(
                  seller
                      ? u.number("id") == l.number("seller_id")
                      : u.number("id") == r.number("buyer_id"),
                  "Request access denied.");
              if (rejectExpiredBorrowRequest(c, r, l)) return -1L;
              require(
                  r.number("revision") == revision
                      && r.is("status", seller ? "PENDING" : "COUNTERED"),
                  "Request or counter has changed; refresh before accepting.");
              if (r.is("type", "GIVEAWAY"))
                require(
                    l.is("status", "RESERVED")
                        && l.get("deleted_at") == null
                        && l.is("seller_status", "ACTIVE"),
                    "Reservation unavailable.");
              else available(l);
              Terms t =
                  new Terms(r.number("price_cents"), r.number("start_at"), r.number("end_at"));
              terms(c, l, r.number("buyer_id"), t, true);
              String type =
                  r.is("type", "SELL") ? "BOUGHT" : r.is("type", "LEND") ? "BORROWED" : "RECEIVED";
              long deal =
                  insert(
                      c,
                      "INSERT INTO deals(request_id,listing_id,buyer_id,seller_id,type,price_cents,start_at,end_at,accepted_at) VALUES(?,?,?,?,?,?,?,?,?)",
                      id,
                      l.number("id"),
                      r.number("buyer_id"),
                      l.number("seller_id"),
                      type,
                      t.price(),
                      type.equals("BORROWED") ? t.start() : now(),
                      t.end(),
                      now());
              execute(
                  c,
                  "UPDATE requests SET status=?,revision=revision+1,updated_at=? WHERE id=?",
                  type.equals("BORROWED") ? "APPROVED" : "ACCEPTED",
                  now(),
                  id);
              execute(
                  c,
                  "UPDATE listings SET status=?,revision=revision+1 WHERE id=?",
                  type.equals("BOUGHT")
                      ? "SOLD"
                      : type.equals("RECEIVED") ? "GIVEN" : t.start() > now() ? "RESERVED" : "LENT",
                  l.number("id"));
              for (Row other :
                  query(
                      c,
                      "SELECT * FROM requests WHERE listing_id=? AND id<>? AND status IN ('PENDING','COUNTERED')",
                      l.number("id"),
                      id)) {
                execute(
                    c,
                    "UPDATE requests SET status='CANCELLED',revision=revision+1,updated_at=? WHERE id=?",
                    now(),
                    other.number("id"));
                notify(
                    c,
                    other.number("buyer_id"),
                    "OFFER_UPDATE",
                    "Another request was accepted for " + l.text("title"),
                    l.number("id"),
                    false);
              }
              notify(
                  c,
                  r.number("buyer_id"),
                  "OFFER_UPDATE",
                  "Accepted: " + l.text("title"),
                  l.number("id"),
                  false);
              notify(
                  c,
                  l.number("seller_id"),
                  "OFFER_UPDATE",
                  "Deal accepted: " + l.text("title"),
                  l.number("id"),
                  false);
              return deal;
            });
    require(
        accepted != -1L,
        "This borrowing request was automatically rejected because its proposed end time has passed.");
    return accepted;
  }

  /**
   * Decline or withdraw an owned request while preserving automatic expiry as its final outcome.
   *
   * <pre>
   * Args:
   * - s: The participating buyer's or seller's active session.
   * - id: The open request being declined or withdrawn.
   * - revision: The exact request version shown to the caller.
   *
   * Returns:
   * - No value; an expired request remains rejected even when this action is refused.
   * </pre>
   */
  public void declineOrWithdraw(Session s, long id, long revision) {
    boolean applied =
        db.transaction(
            c -> {
              Row u = user(c, s, "BUYER", "SELLER"),
                  r = one(c, "SELECT * FROM requests WHERE id=?", id),
                  l = listing(c, r.number("listing_id"));
              require(
                  u.is("role", "BUYER")
                      ? u.number("id") == r.number("buyer_id")
                      : u.number("id") == l.number("seller_id"),
                  "Request access denied.");
              if (rejectExpiredBorrowRequest(c, r, l)) return false;
              require(open(r) && r.number("revision") == revision, "Request has already changed.");
              String status =
                  u.is("role", "BUYER")
                      ? "WITHDRAWN"
                      : r.is("type", "GIVEAWAY") ? "DECLINED" : "REJECTED";
              execute(
                  c,
                  "UPDATE requests SET status=?,revision=revision+1,updated_at=? WHERE id=?",
                  status,
                  now(),
                  id);
              if (r.is("type", "GIVEAWAY")) release(c, l.number("id"));
              notify(
                  c,
                  u.is("role", "BUYER") ? l.number("seller_id") : r.number("buyer_id"),
                  "OFFER_UPDATE",
                  l.text("title") + ": " + status,
                  l.number("id"),
                  false);
              return true;
            });
    require(
        applied,
        "This borrowing request was automatically rejected because its proposed end time has passed.");
  }

  /**
   * Reject an unaccepted borrowing request once its current proposed end time has passed.
   *
   * <pre>
   * Args:
   * - c: The active write transaction, entered only by maintenance or an authorized caller.
   * - r: The stored request, including the latest counter terms.
   * - l: The request's listing, used to identify the seller and readable item title.
   *
   * Returns:
   * - True when the rejection, audit record and both notifications were persisted together.
   * </pre>
   */
  private boolean rejectExpiredBorrowRequest(Connection c, Row r, Row l) throws Exception {
    long current = now();
    if (!r.is("type", "LEND") || !open(r) || r.number("end_at") > current) return false;
    long changed =
        execute(
            c,
            "UPDATE requests SET status='REJECTED',revision=revision+1,updated_at=? WHERE id=? AND type='LEND' AND status IN ('PENDING','COUNTERED') AND end_at<=? AND NOT EXISTS(SELECT 1 FROM deals WHERE request_id=requests.id)",
            current,
            r.number("id"),
            current);
    if (changed == 0) return false;
    String reason =
        "Borrow request for "
            + l.text("title")
            + " was automatically rejected because its proposed end time has passed.";
    notify(c, r.number("buyer_id"), "BORROW_UPDATE", reason, l.number("id"), false);
    notify(c, l.number("seller_id"), "BORROW_UPDATE", reason, l.number("id"), false);
    execute(
        c,
        "INSERT INTO audit(actor_id,action,subject_id,details,created_at) VALUES(NULL,'BORROW_REQUEST_AUTO_REJECTED',?,?,?)",
        r.number("id"),
        reason,
        current);
    return true;
  }

  /**
   * Catch up all expired original and countered borrowing requests under the writer lock.
   *
   * <pre>
   * Args:
   * - c: The active transaction, which serializes simultaneous maintenance workers.
   *
   * Returns:
   * - No value; accepted deals and every historical request row remain unchanged.
   * </pre>
   */
  private void rejectExpiredBorrowRequests(Connection c) throws Exception {
    for (Row r :
        query(
            c,
            "SELECT * FROM requests WHERE type='LEND' AND status IN ('PENDING','COUNTERED') AND end_at<=? AND NOT EXISTS(SELECT 1 FROM deals WHERE request_id=requests.id)",
            now())) {
      rejectExpiredBorrowRequest(c, r, listing(c, r.number("listing_id")));
    }
  }

  private void release(Connection c, long id) throws Exception {
    Row l = listing(c, id);
    if (l.get("deleted_at") == null
        && !l.is("status", "REMOVED")
        && l.is("seller_status", "ACTIVE")
        && scalar(c, "SELECT count(*) FROM deals WHERE listing_id=? AND status='ACTIVE'", id) == 0
        && scalar(
                c,
                "SELECT count(*) FROM requests WHERE listing_id=? AND type='GIVEAWAY' AND status='PENDING'",
                id)
            == 0)
      execute(c, "UPDATE listings SET status='LIVE',revision=revision+1 WHERE id=?", id);
  }

  /**
   * Read accepted and historical deals, including the current overdue flag for each loan.
   *
   * <pre>
   * Args:
   * - s: An administrator or a participant in the returned records.
   *
   * Returns:
   * - Role-scoped deal records. A borrowing deal whose due time has passed can remain overdue
   *   after the system return until the seller confirms receipt.
   * </pre>
   */
  public List<Row> deals(Session s) {
    return db.transaction(
        c -> {
          Row u = user(c, s);
          List<Row> rows =
              query(
                  c,
                  "SELECT d.*,l.title,l.category,b.username buyer,se.username seller FROM deals d JOIN listings l ON l.id=d.listing_id JOIN users b ON b.id=d.buyer_id JOIN users se ON se.id=d.seller_id WHERE "
                      + (u.is("role", "ADMIN")
                          ? "1=1"
                          : u.is("role", "SELLER") ? "d.seller_id=?" : "d.buyer_id=?")
                      + " ORDER BY d.id DESC",
                  u.is("role", "ADMIN") ? new Object[] {} : new Object[] {u.number("id")});
          long current = now();
          for (Row r : rows)
            r.put(
                "overdue",
                r.is("type", "BORROWED")
                        && (r.is("status", "ACTIVE") || r.is("status", "RETURNED"))
                        && r.get("return_confirmed_at") == null
                        && r.number("end_at") <= current
                    ? "OVERDUE"
                    : "");
          return rows;
        });
  }

  /**
   * Complete an owned deal or return a borrowed item exactly once.
   *
   * <p>An expired loan follows the same catch-up path as the maintenance worker, retaining its
   * agreed due date as the effective return time.
   *
   * @param s the active buyer session
   * @param id the owned active deal ID
   * @throws IllegalArgumentException if the session, ownership or active state is invalid
   */
  public void complete(Session s, long id) {
    db.transaction(
        c -> {
          Row u = user(c, s, "BUYER"), d = one(c, "SELECT * FROM deals WHERE id=?", id);
          require(d.number("buyer_id") == u.number("id"), "Deal is not yours.");
          require(d.is("status", "ACTIVE"), "Deal has already completed or returned.");
          boolean expiredBorrow = d.is("type", "BORROWED") && d.number("end_at") <= now();
          if (expiredBorrow) remindBorrow(c, d);
          finish(c, d, expiredBorrow);
          return null;
        });
  }

  /**
   * Record a seller's receipt of an item after the system has closed the borrowing deal.
   *
   * <pre>
   * Args:
   * - s: The authenticated seller who owns the loan.
   * - dealId: The returned borrowing deal to confirm.
   *
   * Returns:
   * - No value; repeated confirmations preserve the first receipt time and original due date.
   * </pre>
   */
  public void confirmBorrowReturn(Session s, long dealId) {
    db.transaction(
        c -> {
          Row seller = user(c, s, "SELLER");
          Row deal = one(c, "SELECT * FROM deals WHERE id=? AND seller_id=?", dealId, seller.number("id"));
          require(
              deal.is("type", "BORROWED") && deal.is("status", "RETURNED"),
              "Only a returned borrowing deal can be confirmed.");
          execute(
              c,
              "UPDATE deals SET return_confirmed_at=? WHERE id=? AND return_confirmed_at IS NULL",
              now(),
              dealId);
          return null;
        });
  }

  /**
   * Persist a due reminder once inside the caller's atomic transaction.
   *
   * @param c the transaction connection
   * @param d the active borrowing deal being processed
   * @throws Exception if the notification or reminder flag cannot be persisted
   */
  private void remindBorrow(Connection c, Row d) throws Exception {
    if (d.number("reminded") == 0 && d.number("end_at") - now() <= (minBorrow == 5 ? 10 : 86400)) {
      notify(
          c,
          d.number("buyer_id"),
          "BORROW_REMINDER",
          "Return reminder for "
              + notificationSubject(c, d.number("listing_id"))
              + ": due "
              + MessagePresentation.hongKongTime(d.number("end_at"))
              + (d.number("end_at") <= now() ? ". The return date has passed." : "."),
          d.number("listing_id"),
          true);
      execute(c, "UPDATE deals SET reminded=1 WHERE id=?", d.number("id"));
    }
  }

  private void finish(Connection c, Row d, boolean automatic) throws Exception {
    String state = d.is("type", "BORROWED") ? "RETURNED" : "COMPLETED";
    String message =
        (state.equals("RETURNED") ? "Returned: " : "Completed: ")
            + notificationSubject(c, d.number("listing_id"))
            + ".";
    execute(
        c,
        "UPDATE deals SET status=?,completed_at=? WHERE id=? AND status='ACTIVE'",
        state,
        automatic ? d.number("end_at") : now(),
        d.number("id"));
    if (d.is("type", "BORROWED")) release(c, d.number("listing_id"));
    notify(c, d.number("seller_id"), "DEAL_COMPLETED", message, d.number("listing_id"), false);
    notify(
        c,
        d.number("buyer_id"),
        "DEAL_COMPLETED",
        message + " You can now rate the seller.",
        d.number("listing_id"),
        false);
  }

  /**
   * Reject expired proposals, deliver reminders and return due loans independently of sessions.
   *
   * <pre>
   * Args:
   * - None. The injected clock supplies the effective current time.
   *
   * Returns:
   * - No value; state changes and notifications commit together.
   * </pre>
   */
  public void runMaintenance() {
    db.transaction(
        c -> {
          rejectExpiredBorrowRequests(c);
          for (Row d : query(c, "SELECT * FROM deals WHERE type='BORROWED' AND status='ACTIVE'")) {
            remindBorrow(c, d);
            if (d.number("end_at") <= now()) finish(c, d, true);
            else if (d.number("start_at") <= now())
              execute(
                  c,
                  "UPDATE listings SET status='LENT',revision=revision+1 WHERE id=? AND status='RESERVED' AND deleted_at IS NULL",
                  d.number("listing_id"));
          }
          execute(c, "DELETE FROM sessions WHERE expires_at<=?", now());
          return null;
        });
  }

  public void startMaintenance() {
    runMaintenance();
    worker =
        Executors.newSingleThreadScheduledExecutor(
            r -> {
              Thread t = new Thread(r, "marketplace-return-worker");
              t.setDaemon(true);
              return t;
            });
    worker.scheduleWithFixedDelay(
        () -> {
          try {
            runMaintenance();
          } catch (RuntimeException e) {
            System.err.println("Maintenance failed: " + e.getMessage());
          }
        },
        1,
        1,
        TimeUnit.SECONDS);
  }

  @Override
  public void close() {
    if (worker != null) worker.shutdownNow();
  }

  private long ensureThread(Connection c, Row l, long buyer) throws Exception {
    execute(
        c,
        "INSERT OR IGNORE INTO threads(listing_id,buyer_id,seller_id,created_at) VALUES(?,?,?,?)",
        l.number("id"),
        buyer,
        l.number("seller_id"),
        now());
    return scalar(
        c, "SELECT id FROM threads WHERE listing_id=? AND buyer_id=?", l.number("id"), buyer);
  }

  /**
   * Open the unique private conversation between a buyer and a listing's seller.
   *
   * @param s the active buyer or owning-seller session
   * @param listingId the accessible listing ID
   * @param buyerId the existing conversation's buyer when opened by a seller
   * @return the conversation ID, creating it atomically on a buyer's first entry
   * @throws IllegalArgumentException if the listing or conversation is not accessible
   */
  public long openChat(Session s, long listingId, long buyerId) {
    return db.transaction(
        c -> {
          Row u = user(c, s, "BUYER", "SELLER"), l = listing(c, listingId);
          accessible(c, u, l);
          if (u.is("role", "BUYER")) return ensureThread(c, l, u.number("id"));
          return scalar(
              c,
              "SELECT id FROM threads WHERE listing_id=? AND buyer_id=? AND seller_id=?",
              listingId,
              buyerId,
              u.number("id"));
        });
  }

  private Row chatMember(Connection c, Session s, long id) throws Exception {
    Row u = user(c, s, "BUYER", "SELLER"), t = one(c, "SELECT * FROM threads WHERE id=?", id);
    require(
        u.number("id") == t.number("buyer_id") || u.number("id") == t.number("seller_id"),
        "Private conversation access denied.");
    return u;
  }

  public List<Row> chats(Session s) {
    return db.transaction(
        c -> {
          Row u = user(c, s, "BUYER", "SELLER");
          return query(
              c,
              "SELECT t.*,l.title,b.username buyer,se.username seller FROM threads t JOIN listings l ON l.id=t.listing_id JOIN users b ON b.id=t.buyer_id JOIN users se ON se.id=t.seller_id WHERE t.buyer_id=? OR t.seller_id=? ORDER BY t.id DESC",
              u.number("id"),
              u.number("id"));
        });
  }

  /**
   * Search an authorized conversation in both stored and displayed message text.
   *
   * <pre>
   * Args:
   * - s: The active conversation participant's session.
   * - thread: The private thread whose membership must be validated first.
   * - search: Case-insensitive text, including either old UTC or displayed Hong Kong dates.
   *
   * Returns:
   * - Chronological original message rows; presentation never rewrites stored snapshots.
   * </pre>
   */
  public List<Row> messages(Session s, long thread, String search) {
    return db.transaction(
        c -> {
          chatMember(c, s, thread);
          List<Row> messages =
              query(
                  c,
                  "SELECT m.id,m.kind,m.content,m.created_at,u.username sender FROM messages m JOIN users u ON u.id=m.sender_id WHERE m.thread_id=? ORDER BY m.id",
                  thread);
          String term = Objects.toString(search, "").toLowerCase(Locale.ROOT);
          return messages.stream()
              .filter(
                  message ->
                      message.text("content").toLowerCase(Locale.ROOT).contains(term)
                          || MessagePresentation.conversation(message)
                              .toLowerCase(Locale.ROOT)
                              .contains(term))
              .toList();
        });
  }

  public void sendMessage(Session s, long thread, String content, String key) {
    db.transaction(
        c -> {
          Row u = chatMember(c, s, thread);
          message(
              c,
              thread,
              u.number("id"),
              "TEXT",
              text(content, 4000, "Message"),
              u.number("id") + ":" + text(key, 200, "Operation key"));
          return null;
        });
  }

  private void message(
      Connection c, long thread, long sender, String kind, String content, String key)
      throws Exception {
    if (scalar(c, "SELECT count(*) FROM messages WHERE operation_key=?", key) > 0) return;
    execute(
        c,
        "INSERT INTO messages(thread_id,sender_id,kind,content,created_at,operation_key) VALUES(?,?,?,?,?,?)",
        thread,
        sender,
        kind,
        content,
        now(),
        key);
    Row t = one(c, "SELECT * FROM threads WHERE id=?", thread);
    notify(
        c,
        t.number("buyer_id") == sender ? t.number("seller_id") : t.number("buyer_id"),
        "NEW_MESSAGE",
        "New message from "
            + one(c, "SELECT username FROM users WHERE id=?", sender).text("username")
            + " about "
            + notificationSubject(c, t.number("listing_id"))
            + ".",
        t.number("listing_id"),
        false);
  }

  public boolean saved(Session s, String kind, String target) {
    return db.transaction(
        c -> {
          Row u = user(c, s, "BUYER");
          String[] names = association(kind);
          return scalar(
                  c,
                  "SELECT count(*) FROM " + names[0] + " WHERE user_id=? AND " + names[1] + "=?",
                  u.number("id"),
                  target)
              > 0;
        });
  }

  private String[] association(String kind) {
    return switch (kind) {
      case "favourite" -> new String[] {"favourites", "listing_id"};
      case "follow" -> new String[] {"follows", "seller_id"};
      case "bookmark" -> new String[] {"bookmarks", "category"};
      default -> throw new IllegalArgumentException("Invalid association.");
    };
  }

  /**
   * Add or remove one association owned by the signed-in buyer.
   *
   * <pre>
   * Args:
   * - s: The active buyer session.
   * - kind: favourite, follow or bookmark.
   * - target: The listing ID, seller ID or category, according to kind.
   * - save: True to add, false to remove.
   *
   * Returns:
   * - No value; repeated saves or removals do not create duplicate associations.
   * </pre>
   */
  public void saveAssociation(Session s, String kind, String target, boolean save) {
    db.transaction(
        c -> {
          Row u = user(c, s, "BUYER");
          String[] n = association(kind);
          if (save) {
            if (kind.equals("favourite")) accessible(c, u, listing(c, Long.parseLong(target)));
            if (kind.equals("follow"))
              one(
                  c,
                  "SELECT id FROM users WHERE id=? AND role='SELLER' AND status='ACTIVE'",
                  target);
            if (kind.equals("bookmark")) require(CATEGORIES.contains(target), "Invalid category.");
            execute(c, "INSERT OR IGNORE INTO " + n[0] + " VALUES(?,?)", u.number("id"), target);
          } else
            execute(
                c,
                "DELETE FROM " + n[0] + " WHERE user_id=? AND " + n[1] + "=?",
                u.number("id"),
                target);
          return null;
        });
  }

  /**
   * Read only the authenticated recipient's notifications, with urgent entries first.
   *
   * @param s the active recipient session
   * @param archived whether to read the archived rather than current board
   * @return timestamped projections with readable context and display_message, retaining the
   *     original message and internal references for history
   */
  public List<Row> notifications(Session s, boolean archived) {
    return db.transaction(
        c -> {
          Row u = user(c, s);
          List<Row> notices =
              query(
                  c,
                  "SELECT * FROM notifications WHERE user_id=? AND archived=? ORDER BY urgent DESC,created_at DESC,id DESC",
                  u.number("id"),
                  archived ? 1 : 0);
          for (Row notice : notices) {
            notice.put("context", notificationContext(c, u, notice));
            notice.put(
                "display_message",
                u.is("role", "ADMIN")
                    ? notice.text("message")
                    : MessagePresentation.notification(
                        notice,
                        List.of("BORROW_REMINDER", "DEAL_COMPLETED", "NEW_MESSAGE")
                                .contains(notice.text("category"))
                            ? notificationSubject(c, notice.number("ref_id"))
                            : "this item"));
          }
          return notices;
        });
  }

  /** Resolve a display name while preserving readable notifications with missing old references. */
  private String notificationSubject(Connection c, long listingId) throws Exception {
    List<Row> subjects = query(c, "SELECT title FROM listings WHERE id=?", listingId);
    return subjects.isEmpty() || subjects.getFirst().text("title").isBlank()
        ? "this item"
        : subjects.getFirst().text("title");
  }

  /**
   * Resolve descriptive context only after the notification's recipient has been authenticated.
   *
   * <pre>
   * Args:
   * - c: The current notification-read transaction.
   * - recipient: The authenticated owner of the selected notification board.
   * - notice: A notification already restricted to that recipient.
   *
   * Returns:
   * - A human-readable subject description, without raw identifiers or private account fields.
   * </pre>
   */
  private String notificationContext(Connection c, Row recipient, Row notice) throws Exception {
    if (notice.get("ref_id") == null) return "No related item";
    long ref = notice.number("ref_id");
    switch (notice.text("category")) {
      case "LISTING_SUBMITTED":
      case "LISTING_APPROVED":
      case "LISTING_REJECTED":
      case "LISTING_REMOVED":
      case "FOLLOWED_SELLER_LISTING":
      case "NEW_REQUEST":
      case "OFFER_UPDATE":
      case "BORROW_UPDATE":
      case "CLAIM_UPDATE":
      case "NEW_MESSAGE":
      case "BORROW_REMINDER":
      case "DEAL_COMPLETED":
        return notificationListingContext(c, ref);
      case "RATING_RECEIVED":
      case "REVIEW_REPLY":
        List<Row> reviews =
            query(
                c,
                "SELECT l.title,r.score FROM reviews r JOIN deals d ON d.id=r.deal_id JOIN listings l ON l.id=d.listing_id WHERE r.id=?",
                ref);
        if (reviews.isEmpty()) return "No related item";
        Row review = reviews.getFirst();
        return "Review for: " + review.text("title") + " (" + review.number("score") + " stars)";
      case "REPORT_UPDATE":
        List<Row> reports =
            query(
                c,
                "SELECT p.status,coalesce(l.title,review_listing.title,'') title,CASE WHEN p.listing_id IS NOT NULL THEN 'Listing' ELSE 'Review' END target_type FROM reports p LEFT JOIN listings l ON l.id=p.listing_id LEFT JOIN reviews r ON r.id=p.review_id LEFT JOIN deals d ON d.id=r.deal_id LEFT JOIN listings review_listing ON review_listing.id=d.listing_id WHERE p.id=?",
                ref);
        if (reports.isEmpty()) return "No related item";
        Row report = reports.getFirst();
        return "Report: "
            + report.text("target_type")
            + (report.text("title").isBlank() ? "" : " for " + report.text("title"))
            + " ("
            + report.text("status")
            + ")";
      case "ACCOUNT_UPDATE":
        // Administrative account notices reference a user; request cancellations reference a
        // listing.
        if (!recipient.is("role", "ADMIN")) return notificationListingContext(c, ref);
        List<Row> accounts =
            query(c, "SELECT username,full_name,status FROM users WHERE id=?", ref);
        if (accounts.isEmpty()) return "No related item";
        Row account = accounts.getFirst();
        return "Account: "
            + account.text("full_name")
            + " (@"
            + account.text("username")
            + ") ("
            + account.text("status")
            + ")";
      default:
        return "No related item";
    }
  }

  private String notificationListingContext(Connection c, long listingId) throws Exception {
    List<Row> listings = query(c, "SELECT title,status FROM listings WHERE id=?", listingId);
    if (listings.isEmpty()) return "No related item";
    Row related = listings.getFirst();
    String title = related.text("title").isBlank() ? "Untitled listing" : related.text("title");
    return "Listing: " + title + " (" + related.text("status") + ")";
  }

  /**
   * Count unread current-board notifications for one authenticated recipient.
   *
   * @param s the active recipient session
   * @return the number of unread, unarchived notifications
   */
  public long unread(Session s) {
    return db.transaction(
        c -> {
          Row u = user(c, s);
          return scalar(
              c,
              "SELECT count(*) FROM notifications WHERE user_id=? AND is_read=0 AND archived=0",
              u.number("id"));
        });
  }

  /**
   * Apply one supported action to an owned notification.
   *
   * @param s the active recipient session
   * @param id the owned notification ID
   * @param action read, archive, restore or delete
   * @throws IllegalArgumentException if ownership or the action is invalid
   */
  public void notificationAction(Session s, long id, String action) {
    db.transaction(
        c -> {
          Row u = user(c, s);
          one(c, "SELECT id FROM notifications WHERE id=? AND user_id=?", id, u.number("id"));
          String sql =
              switch (action) {
                case "read" -> "UPDATE notifications SET is_read=1 WHERE id=?";
                case "archive" -> "UPDATE notifications SET archived=1 WHERE id=?";
                case "restore" -> "UPDATE notifications SET archived=0 WHERE id=?";
                case "delete" -> "DELETE FROM notifications WHERE id=?";
                default -> throw new IllegalArgumentException("Invalid notification action.");
              };
          execute(c, sql, id);
          return null;
        });
  }

  /**
   * Submit the buyer's single rating for a completed or returned deal.
   *
   * @param s the active owning-buyer session
   * @param deal the completed or returned deal ID
   * @param score an integer rating from one to five
   * @param comment the required written feedback
   * @param anonymous whether public projections should conceal the buyer identity
   * @return the created review ID
   * @throws IllegalArgumentException if the deal, rating or duplicate-review check fails
   */
  public long review(Session s, long deal, int score, String comment, boolean anonymous) {
    return db.transaction(
        c -> {
          Row u = user(c, s, "BUYER"), d = one(c, "SELECT * FROM deals WHERE id=?", deal);
          require(
              d.number("buyer_id") == u.number("id")
                  && List.of("COMPLETED", "RETURNED").contains(d.text("status")),
              "Only your completed or returned deals can be reviewed.");
          require(score >= 1 && score <= 5, "Rating must be 1-5.");
          text(comment, 2000, "Review");
          require(
              scalar(c, "SELECT count(*) FROM reviews WHERE deal_id=?", deal) == 0,
              "This deal already has a review.");
          long id =
              insert(
                  c,
                  "INSERT INTO reviews(deal_id,buyer_id,seller_id,score,comment,anonymous,created_at) VALUES(?,?,?,?,?,?,?)",
                  deal,
                  u.number("id"),
                  d.number("seller_id"),
                  score,
                  comment,
                  anonymous ? 1 : 0,
                  now());
          notify(
              c,
              d.number("seller_id"),
              "RATING_RECEIVED",
              "New " + score + "-star review",
              id,
              false);
          return id;
        });
  }

  /**
   * Read seller feedback ordered by recency or helpfulness.
   *
   * <pre>
   * Args:
   * - s: The active viewer session.
   * - seller: A seller ID, or zero to include all sellers.
   * - helpful: True to sort by helpful-vote count first; false to sort by date first.
   *
   * Returns:
   * - Reviews with helpful counts and viewer vote state. Nonadministrators cannot see hidden
   *   reviews or the original buyer and deal identity of anonymous reviews.
   * </pre>
   */
  public List<Row> reviews(Session s, long seller, boolean helpful) {
    return db.transaction(
        c -> {
          Row u = user(c, s);
          List<Row> rows =
              query(
                  c,
                  "SELECT r.*,b.username buyer,se.username seller,"
                      + "(SELECT count(*) FROM votes WHERE review_id=r.id) helpful,"
                      + "r.buyer_id=? own_review,EXISTS(SELECT 1 FROM votes WHERE review_id=r.id AND user_id=?) voted_helpful "
                      + "FROM reviews r JOIN users b ON b.id=r.buyer_id JOIN users se ON se.id=r.seller_id "
                      + "WHERE (?=0 OR r.seller_id=?) AND (?=1 OR r.hidden=0) ORDER BY "
                      + (helpful ? "helpful DESC," : "")
                      + "r.created_at DESC,r.id DESC",
                  u.number("id"),
                  u.number("id"),
                  seller,
                  seller,
                  u.is("role", "ADMIN") ? 1 : 0);
          for (Row r : rows)
            if (!u.is("role", "ADMIN") && r.number("anonymous") == 1) {
              r.put("buyer", "Anonymous");
              r.remove("buyer_id");
              r.remove("deal_id");
            }
          return rows;
        });
  }

  /**
   * Read a review and its retained transaction context for an authorized administrator.
   *
   * <pre>
   * Args:
   * - s: An active administrator session, checked again on every detail request.
   * - id: The review to inspect, including hidden reviews and historical targets.
   *
   * Returns:
   * - Review, real participant names, listing context and the agreed deal terms.
   *   Public anonymous-review projections are not changed by this administrator-only read.
   * </pre>
   */
  public Row adminReviewDetail(Session s, long id) {
    return db.transaction(
        c -> {
          user(c, s, "ADMIN");
          return one(
              c,
              "SELECT r.*,b.username buyer,se.username seller,l.title listing_title,l.type listing_type,l.status listing_status,l.category,l.location,d.listing_id,d.type deal_type,d.status deal_status,d.price_cents deal_price_cents,d.start_at deal_start_at,d.end_at deal_end_at,d.accepted_at deal_accepted_at,d.completed_at deal_completed_at FROM reviews r JOIN deals d ON d.id=r.deal_id JOIN listings l ON l.id=d.listing_id JOIN users b ON b.id=r.buyer_id JOIN users se ON se.id=r.seller_id WHERE r.id=?",
              id);
        });
  }

  /**
   * Record one helpful vote from a buyer on another buyer's visible review.
   *
   * <pre>
   * Args:
   * - s: The active buyer session.
   * - id: The visible review to mark helpful.
   *
   * Returns:
   * - No value; a repeated vote from the same buyer leaves the total unchanged.
   * </pre>
   */
  public void helpful(Session s, long id) {
    db.transaction(
        c -> {
          Row u = user(c, s, "BUYER");
          Row r = one(c, "SELECT * FROM reviews WHERE id=? AND hidden=0", id);
          require(r.number("buyer_id") != u.number("id"), "You cannot vote for your own review.");
          execute(c, "INSERT OR IGNORE INTO votes VALUES(?,?)", u.number("id"), id);
          return null;
        });
  }

  public void reply(Session s, long id, String reply) {
    db.transaction(
        c -> {
          Row u = user(c, s, "SELLER"),
              r = one(c, "SELECT * FROM reviews WHERE id=? AND seller_id=? AND hidden=0", id, u.number("id"));
          execute(
              c,
              "UPDATE reviews SET reply=?,replied_at=? WHERE id=?",
              text(reply, 2000, "Reply"),
              now(),
              id);
          notify(c, r.number("buyer_id"), "REVIEW_REPLY", "Seller replied: " + reply, id, false);
          return null;
        });
  }

  public void storeSentiment(Session s, long id, String value) {
    db.transaction(
        c -> {
          Row u = user(c, s, "SELLER");
          one(c, "SELECT id FROM reviews WHERE id=? AND seller_id=? AND hidden=0", id, u.number("id"));
          require(
              List.of("positive", "neutral", "negative").contains(value),
              "Invalid AI sentiment result.");
          execute(c, "UPDATE reviews SET sentiment=? WHERE id=?", value, id);
          return null;
        });
  }

  /**
   * Remove a review from public feedback while retaining it for administrator inspection.
   *
   * <pre>
   * Args:
   * - s: The active administrator session.
   * - id: The exact visible review to hide.
   * - reason: A required moderation reason, stored in the audit record.
   *
   * Returns:
   * - No value; visibility and the audit entry are saved together. Hidden reviews no longer
   *   contribute to the seller's public average.
   * </pre>
   */
  public void hideReview(Session s, long id, String reason) {
    db.transaction(
        c -> {
          Row u = user(c, s, "ADMIN");
          require(
              hideVisibleReview(c, u.number("id"), id, text(reason, 1000, "Moderation reason")),
              "This review is already hidden or no longer exists.");
          return null;
        });
  }

  private boolean hideVisibleReview(Connection c, long administrator, long id, String reason)
      throws Exception {
    if (execute(c, "UPDATE reviews SET hidden=1 WHERE id=? AND hidden=0", id) == 0) return false;
    audit(c, administrator, "HIDE_REVIEW", id, reason);
    return true;
  }

  /**
   * Submit a report only while its target remains eligible for moderation.
   *
   * <pre>
   * Args:
   * - s: The active buyer, or the seller reporting their own received review.
   * - id: The listing or review identity.
   * - rating: Whether the target is a received review instead of a listing.
   * - reason: The nonblank explanation confirmed by the reporter.
   *
   * Returns:
   * - No value; one report and its administrator notifications commit together.
   *   Historical listing access does not authorize a new report after removal.
   * </pre>
   */
  public void report(Session s, long id, boolean rating, String reason) {
    db.transaction(
        c -> {
          Row u = user(c, s, rating ? "SELLER" : "BUYER");
          if (rating)
            one(c, "SELECT id FROM reviews WHERE id=? AND seller_id=? AND hidden=0", id, u.number("id"));
          else {
            Row target = listing(c, id);
            accessible(c, u, target);
            require(
                publicListing(target),
                "This listing is removed, deleted or no longer public and cannot be reported.");
          }
          long report =
              insert(
                  c,
                  "INSERT INTO reports(reporter_id,listing_id,review_id,reason,created_at) VALUES(?,?,?,?,?)",
                  u.number("id"),
                  rating ? null : id,
                  rating ? id : null,
                  text(reason, 1000, "Report reason"),
                  now());
          admins(
              c,
              "REPORT_UPDATE",
              "New " + (rating ? "review" : "listing") + " report #" + report,
              report,
              true);
          return null;
        });
  }

  private static final String REPORT_WITH_TARGET =
      """
      SELECT p.*, CASE
        WHEN l.deleted_at IS NOT NULL THEN 'DELETED'
        WHEN p.listing_id IS NOT NULL THEN l.status
        WHEN r.hidden <> 0 THEN 'HIDDEN'
        ELSE 'VISIBLE'
      END AS target_status
      FROM reports p
      LEFT JOIN listings l ON l.id=p.listing_id
      LEFT JOIN reviews r ON r.id=p.review_id
      """;

  enum ReportDecision {
    UPHOLD,
    REVIEW_ONLY,
    DISMISS
  }

  /**
   * Read moderation reports with the current state of each target, including historical targets.
   *
   * <pre>
   * Args:
   * - s: The active administrator session.
   *
   * Returns:
   * - Report history and live target status, kept separate from each report's decision status.
   * </pre>
   */
  public List<Row> reports(Session s) {
    return db.transaction(
        c -> {
          user(c, s, "ADMIN");
          return query(c, REPORT_WITH_TARGET + "ORDER BY p.created_at DESC,p.id DESC");
        });
  }

  static boolean reportTargetAlreadyModerated(Row report) {
    return switch (report.text("target_status")) {
      case "REMOVED", "DELETED", "HIDDEN" -> true;
      default -> false;
    };
  }

  /** Resolve a pending report by moderating its eligible target or dismissing the report. */
  public void resolveReport(Session s, long id, boolean uphold, String note) {
    decideReport(s, id, uphold ? ReportDecision.UPHOLD : ReportDecision.DISMISS, note);
  }

  /**
   * Record a report decision after checking the target again under the database writer lock.
   *
   * <pre>
   * Args:
   * - s: The active administrator session.
   * - id: The pending report to handle.
   * - decision: Moderate an eligible target, record a review of an already moderated target,
   *   or dismiss the report.
   * - note: The written resolution supplied by the administrator.
   *
   * Returns:
   * - No value; the decision, notifications and any first-time moderation commit together.
   * </pre>
   */
  void decideReport(Session s, long id, ReportDecision decision, String note) {
    db.transaction(
        c -> {
          Row u = user(c, s, "ADMIN"), r = one(c, REPORT_WITH_TARGET + "WHERE p.id=?", id);
          require(r.is("status", "PENDING"), "Report already resolved (" + r.text("status") + ").");
          String resolution = text(note, 1000, "Resolution note");
          boolean moderated = reportTargetAlreadyModerated(r);
          switch (decision) {
            case UPHOLD -> {
              require(
                  !moderated,
                  "The target has already been removed or hidden. Record the report decision without changing it.");
              if (r.get("listing_id") != null)
                remove(c, u.number("id"), listing(c, r.number("listing_id")), resolution, false);
              else hideVisibleReview(c, u.number("id"), r.number("review_id"), resolution);
            }
            case REVIEW_ONLY ->
                require(moderated, "Use Record as reviewed after the target has been removed or hidden.");
            case DISMISS -> {}
          }
          execute(
              c,
              "UPDATE reports SET status=?,resolution=?,handler_id=?,resolved_at=? WHERE id=?",
              decision == ReportDecision.DISMISS ? "DISMISSED" : "REVIEWED",
              resolution,
              u.number("id"),
              now(),
              id);
          String message =
              switch (decision) {
                case UPHOLD -> "Your report has been reviewed: ";
                case REVIEW_ONLY -> "Your report has been reviewed; the target was already moderated: ";
                case DISMISS -> "Your report was dismissed: ";
              };
          notify(c, r.number("reporter_id"), "REPORT_UPDATE", message + resolution, id, false);
          return null;
        });
  }

  public List<Row> users(Session s) {
    return db.transaction(
        c -> {
          user(c, s, "ADMIN");
          return query(
              c,
              "SELECT u.id,u.username,u.full_name,u.role,u.admin_level,u.status,u.verified,u.last_login,u.created_at,(SELECT count(*) FROM listings WHERE seller_id=u.id) listings,(SELECT count(*) FROM deals WHERE buyer_id=u.id OR seller_id=u.id) deals FROM users u ORDER BY u.id");
        });
  }

  /**
   * Inspect an account's permitted profile and activity without exposing credentials.
   *
   * <pre>
   * Args:
   * - s: The active administrator session, rechecked inside the transaction.
   * - id: The account to inspect, including deactivated or deleted accounts.
   *
   * Returns:
   * - An explicit profile projection, activity counts and at most twenty recent audit entries.
   *   Password hashes and session tokens are never selected.
   * </pre>
   */
  public Row userDetail(Session s, long id) {
    return db.transaction(
        c -> {
          user(c, s, "ADMIN");
          Row detail =
              one(
                  c,
                  "SELECT u.id,u.username,u.full_name,u.role,u.admin_level,u.status,u.avatar,u.created_at,u.last_login,u.deleted_at,CASE WHEN u.role='BUYER' THEN u.residence ELSE '' END residence,CASE WHEN u.role='SELLER' THEN u.bio ELSE '' END bio,CASE WHEN u.role='SELLER' THEN u.location ELSE '' END location,CASE WHEN u.role='SELLER' THEN u.verified ELSE 0 END verified,(SELECT count(*) FROM listings WHERE seller_id=u.id) listings,(SELECT count(*) FROM deals WHERE buyer_id=u.id OR seller_id=u.id) deals FROM users u WHERE u.id=?",
                  id);
          detail.put(
              "recent_activity",
              query(
                  c,
                  "SELECT action,details,created_at FROM audit WHERE actor_id=? OR (subject_id=? AND action IN ('ADD_USER','EDIT_USER','ACCOUNT_ACTIVE','ACCOUNT_DEACTIVATED','ACCOUNT_DELETED')) ORDER BY created_at DESC,id DESC LIMIT 20",
                  id,
                  id));
          return detail;
        });
  }

  /**
   * Create a buyer/seller account, or an ordinary administrator under super-admin authority.
   *
   * <pre>
   * Args:
   * - s: The active administrator session, rechecked inside the transaction.
   * - username: The new globally unique login name.
   * - name: The new account's nonblank full name.
   * - password: An initial password satisfying the shared strength rules.
   * - role: BUYER, SELLER or ADMIN; creating ADMIN requires SUPER_ADMIN.
   *
   * Returns:
   * - The new account identity. This operation never grants SUPER_ADMIN authority.
   * </pre>
   */
  public long addAccount(Session s, String username, String name, String password, String role) {
    return db.transaction(
        c -> {
          Row u = user(c, s, "ADMIN");
          require(List.of("BUYER", "SELLER", "ADMIN").contains(role), "Invalid account type.");
          if (role.equals("ADMIN"))
            require(
                u.is("admin_level", "SUPER_ADMIN"),
                "Only a super administrator can create administrator accounts.");
          long id = addUser(c, username, name, password, role, "", "", "");
          audit(c, u.number("id"), "ADD_USER", id, role);
          admins(c, "ACCOUNT_UPDATE", "Account added: " + username, id, false);
          return id;
        });
  }

  /**
   * Validate fixed administrator hierarchy before an account-management operation.
   *
   * <pre>
   * Args:
   * - c: The current transaction connection.
   * - actor: The authenticated administrator performing the action.
   * - id: The selected account, distinct from the actor.
   *
   * Returns:
   * - The manageable account. Only a super administrator may manage ordinary admins;
   *   super-admin accounts use their own profile and cannot be demoted or removed here.
   * </pre>
   */
  private Row managedAccount(Connection c, Row actor, long id) throws Exception {
    Row target = one(c, "SELECT * FROM users WHERE id=?", id);
    require(id != actor.number("id"), "Use Manage profile to edit your own account.");
    if (target.is("role", "ADMIN")) {
      require(
          actor.is("admin_level", "SUPER_ADMIN"),
          "Only a super administrator can manage administrator accounts.");
      require(
          !target.is("admin_level", "SUPER_ADMIN"),
          "Super administrator accounts cannot be changed through account management.");
    }
    return target;
  }

  /**
   * Update an account name and seller identity badge while retaining existing optional fields.
   *
   * <pre>
   * Args:
   * - s: The active administrator session.
   * - id: The manageable account identity.
   * - name: The nonblank updated full name.
   * - verified: Whether an administrator has verified a seller's identity.
   *
   * Returns:
   * - No value; the compatible operation preserves profile fields not supplied by older callers.
   * </pre>
   */
  public void editAccount(Session s, long id, String name, boolean verified) {
    db.transaction(
        c -> {
          Row u = user(c, s, "ADMIN"), target = managedAccount(c, u, id);
          saveAccountProfile(
              c,
              u,
              target,
              name,
              target.text("residence"),
              target.text("bio"),
              target.text("location"),
              verified);
          return null;
        });
  }

  /**
   * Atomically edit the role-specific profile fields available to account management.
   *
   * <pre>
   * Args:
   * - s: The active administrator session.
   * - id: A buyer/seller account, or an ordinary admin managed by a super administrator.
   * - name: The nonblank full name, up to 120 characters.
   * - residence: The optional buyer residence, up to 200 characters; ignored for other roles.
   * - bio: The optional seller biography, up to 2000 characters; ignored for other roles.
   * - location: The optional seller meet-up locations, up to 500 characters; ignored for other roles.
   * - verified: The administrator-verified identity badge, applicable only to sellers.
   *
   * Returns:
   * - No value; permitted changes, audit and account-update notifications commit together.
   * </pre>
   */
  public void editAccount(
      Session s,
      long id,
      String name,
      String residence,
      String bio,
      String location,
      boolean verified) {
    db.transaction(
        c -> {
          Row actor = user(c, s, "ADMIN"), target = managedAccount(c, actor, id);
          saveAccountProfile(c, actor, target, name, residence, bio, location, verified);
          return null;
        });
  }

  private void saveAccountProfile(
      Connection c,
      Row actor,
      Row target,
      String name,
      String residence,
      String bio,
      String location,
      boolean verified)
      throws Exception {
    require(!target.is("status", "DELETED"), "Deleted account cannot be edited.");
    String savedName = text(name, 120, "Full name");
    String savedResidence =
        target.is("role", "BUYER")
            ? optionalAccountText(residence, 200, "Residence hall / off-campus")
            : target.text("residence");
    String savedBio =
        target.is("role", "SELLER")
            ? optionalAccountText(bio, 2000, "Seller bio")
            : target.text("bio");
    String savedLocation =
        target.is("role", "SELLER")
            ? optionalAccountText(location, 500, "Preferred meet-up locations")
            : target.text("location");
    long id = target.number("id");
    execute(
        c,
        "UPDATE users SET full_name=?,residence=?,bio=?,location=?,verified=? WHERE id=?",
        savedName,
        savedResidence,
        savedBio,
        savedLocation,
        target.is("role", "SELLER") && verified ? 1 : 0,
        id);
    audit(c, actor.number("id"), "EDIT_USER", id, savedName);
    admins(c, "ACCOUNT_UPDATE", "Account updated: " + target.text("username"), id, false);
  }

  private String optionalAccountText(String value, int max, String name) {
    require(value != null && value.length() <= max, name + " must be at most " + max + " characters.");
    return value.strip();
  }

  /**
   * Change account availability without destroying accepted deals or private history.
   *
   * <pre>
   * Args:
   * - s: The active administrator session.
   * - id: A buyer/seller account, or an ordinary admin managed by a super admin.
   * - status: ACTIVE, DEACTIVATED or irreversible soft-deletion state DELETED.
   *
   * Returns:
   * - No value; sessions, unresolved requests and audit records change atomically.
   * </pre>
   *
   * @param s the active administrator session
   * @param id the permitted buyer, seller or ordinary administrator account ID
   * @param status ACTIVE, DEACTIVATED or the irreversible soft-deletion state DELETED
   * @throws IllegalArgumentException if the target, state or authority is invalid
   */
  public void accountStatus(Session s, long id, String status) {
    db.transaction(
        c -> {
          Row admin = user(c, s, "ADMIN"), target = managedAccount(c, admin, id);
          require(List.of("ACTIVE", "DEACTIVATED", "DELETED").contains(status), "Invalid status.");
          require(!target.is("status", "DELETED"), "Deleted account cannot be restored.");
          execute(
              c,
              "UPDATE users SET status=?,deleted_at=CASE WHEN ?='DELETED' THEN ? ELSE deleted_at END WHERE id=?",
              status,
              status,
              now(),
              id);
          execute(c, "DELETE FROM sessions WHERE user_id=?", id);
          if (!status.equals("ACTIVE")) {
            for (Row r :
                query(
                    c,
                    "SELECT r.* FROM requests r JOIN listings l ON l.id=r.listing_id WHERE (r.buyer_id=? OR l.seller_id=?) AND r.status IN ('PENDING','COUNTERED')",
                    id,
                    id)) {
              execute(
                  c,
                  "UPDATE requests SET status='CANCELLED',revision=revision+1,updated_at=? WHERE id=?",
                  now(),
                  r.number("id"));
              if (r.is("type", "GIVEAWAY")) release(c, r.number("listing_id"));
              Row l = listing(c, r.number("listing_id"));
              notify(
                  c,
                  r.number("buyer_id"),
                  "ACCOUNT_UPDATE",
                  "Request cancelled because an account became unavailable",
                  l.number("id"),
                  true);
              notify(
                  c,
                  l.number("seller_id"),
                  "ACCOUNT_UPDATE",
                  "Request cancelled because an account became unavailable",
                  l.number("id"),
                  true);
            }
          } else
            for (Row l :
                query(
                    c,
                    "SELECT id FROM listings WHERE seller_id=? AND type IN ('LEND','GIVEAWAY') AND status IN ('RESERVED','LENT')",
                    id)) release(c, l.number("id"));
          audit(c, admin.number("id"), "ACCOUNT_" + status, id, target.text("username"));
          admins(c, "ACCOUNT_UPDATE", target.text("username") + ": " + status, id, false);
          return null;
        });
  }

  public List<Row> auditLog(Session s) {
    return db.transaction(
        c -> {
          user(c, s, "ADMIN");
          return query(c, "SELECT * FROM audit ORDER BY id DESC");
        });
  }

  public String preference(Session s, String name) {
    return db.transaction(
        c -> {
          Row u = user(c, s);
          List<Row> rows =
              query(
                  c,
                  "SELECT value FROM preferences WHERE user_id=? AND name=?",
                  u.number("id"),
                  name);
          return rows.isEmpty() ? "" : rows.getFirst().text("value");
        });
  }

  public void preference(Session s, String name, String value) {
    db.transaction(
        c -> {
          Row u = user(c, s);
          execute(
              c,
              "INSERT INTO preferences VALUES(?,?,?) ON CONFLICT(user_id,name) DO UPDATE SET value=excluded.value",
              u.number("id"),
              text(name, 100, "Preference name"),
              value);
          return null;
        });
  }

  /**
   * Aggregate a seller's timed views, requests and completed deals in a selected date range.
   *
   * @param s the active seller session
   * @param from the inclusive starting timestamp in epoch seconds
   * @param to the inclusive ending timestamp in epoch seconds
   * @param weekly true for weekly buckets, or false for monthly buckets
   * @return period, metric and value projections scoped to the authenticated seller
   */
  public List<Row> statistics(Session s, long from, long to, boolean weekly) {
    return db.transaction(
        c -> {
          Row u = user(c, s, "SELLER");
          String bucket = weekly ? "%Y-W%W" : "%Y-%m";
          return query(
              c,
              "SELECT period,metric,count(*) value FROM (SELECT strftime('"
                  + bucket
                  + "',v.created_at,'unixepoch','+8 hours') period,'Views' metric FROM views v JOIN listings l ON l.id=v.listing_id WHERE l.seller_id=? AND v.created_at BETWEEN ? AND ? UNION ALL SELECT strftime('"
                  + bucket
                  + "',r.created_at,'unixepoch','+8 hours'),'Requests' FROM requests r JOIN listings l ON l.id=r.listing_id WHERE l.seller_id=? AND r.created_at BETWEEN ? AND ? UNION ALL SELECT strftime('"
                  + bucket
                  + "',completed_at,'unixepoch','+8 hours'),'Completed deals' FROM deals WHERE seller_id=? AND status IN ('COMPLETED','RETURNED') AND completed_at BETWEEN ? AND ?) GROUP BY period,metric ORDER BY period",
              u.number("id"),
              from,
              to,
              u.number("id"),
              from,
              to,
              u.number("id"),
              from,
              to);
        });
  }

  public void seedDemo(Session s) {
    db.transaction(
        c -> {
          user(c, s, "ADMIN");
          require(
              scalar(c, "SELECT count(*) FROM users WHERE username='alice'") == 0,
              "Demo data already exists.");
          addUser(c, "alice", "Alice Chan", "BuyerDemo!2026", "BUYER", "Hall I", "", "");
          addUser(c, "bob", "Bob Lee", "BuyerDemo!2026", "BUYER", "Hall II", "", "");
          long seller =
              addUser(
                  c,
                  "charlie",
                  "Charlie Wong",
                  "SellerDemo!2026",
                  "SELLER",
                  "",
                  "Campus seller",
                  "Library");
          execute(c, "UPDATE users SET verified=1 WHERE id=?", seller);
          String[] titles = {"Calculus textbook", "Study desk lamp", "Badminton racket"};
          String[] types = {"SELL", "LEND", "GIVEAWAY"};
          String[] photos = {
            DemoImages.photo(
                "Calculus textbook",
                new java.awt.Color(47, 85, 151),
                new java.awt.Color(126, 166, 216)),
            DemoImages.photo(
                "Study desk lamp",
                new java.awt.Color(20, 110, 100),
                new java.awt.Color(120, 200, 180)),
            DemoImages.photo(
                "Badminton racket",
                new java.awt.Color(170, 80, 40),
                new java.awt.Color(240, 170, 90))
          };
          for (int i = 0; i < 3; i++)
            insert(
                c,
                "INSERT INTO listings(seller_id,title,category,type,item_condition,description,price_cents,duration_seconds,location,photos,status,created_at,updated_at,submitted_at,posted_at) VALUES(?,?,?,?,?,?,?,?,?,?,'LIVE',?,?,?,?)",
                seller,
                titles[i],
                i == 0 ? "Books" : i == 1 ? "Electronics" : "Sports",
                types[i],
                "USED",
                "A useful campus item. Please inspect it at the meet-up before completing the deal.",
                i == 0 ? 8000 : 0,
                i == 1 ? 2592000 : 0,
                "Library",
                JSON.toJson(List.of(photos[i])),
                now(),
                now(),
                now(),
                now());
          return null;
        });
  }
}
