/**
 * English UI text. EVERY user-visible string lives in a file like this, never inline in components.
 * Nepali comes later as ne.ts with exactly the same keys (typed as Messages, so a missing key won't compile).
 */
const en = {
    app: {
      name: 'PharmaPlus',
    },
    login: {
      subtitle: 'Sign in to continue',
      username: 'Username',
      password: 'Password',
      submit: 'Sign in',
      usernameRequired: 'Please enter your username.',
      passwordRequired: 'Please enter your password.',
      lockoutHint: 'Repeated failed attempts lock the account for a while.',
    },
    home: {
        signedInAs: 'Signed in as {{name}}',
        logout: 'Sign out',
        welcome: 'Welcome, {{name}}',
        welcomeHint: 'Choose an area from the menu to get started.',
      },
      nav: {
        home: 'Home',
        organization: 'Organization',
      },
      userMenu: {
        changePassword: 'Change password',
        logout: 'Sign out',
      },
      idle: {
        title: 'Still there?',
        body: 'For your security you will be signed out in {{seconds}} seconds.',
        stay: 'Stay signed in',
        logout: 'Sign out now',
        ended: 'You were signed out after a period of inactivity.',
      },
      notFound: {
        title: 'Page not found',
        back: 'Go to home',
      },
      companies: {
        title: 'Companies',
        comingSoon: 'The company screens arrive in the next file.',
    },
    password: {
        title: 'Choose a new password',
        forcedIntro: 'For your security, choose a new password before you continue.',
        guidance: 'Tip: a long phrase of several words is both strong and easy to remember.',
        current: 'Current password',
        new: 'New password',
        confirm: 'Confirm new password',
        submit: 'Change password',
        currentRequired: 'Please enter your current password.',
        newRequired: 'Please enter a new password.',
        confirmRequired: 'Please confirm the new password.',
        mismatch: 'The two new passwords do not match.',
        currentIncorrect: 'The current password is incorrect.',
        rulesTitle: 'The new password does not meet these rules:',
        rules: {
          BLANK: 'It must not be empty.',
          TOO_SHORT: 'At least {{minLength}} characters.',
          TOO_LONG: 'At most {{maxBytes}} bytes (a Nepali letter counts as 3).',
          CONTAINS_USERNAME: 'It must not contain your username.',
          SAME_AS_CURRENT: 'It must be different from your current password.',
        },
        changed: 'Password changed.',
    },
    errors: {
      invalidCredentials: 'Incorrect username or password.',
      network: 'Cannot reach the server. Check your connection and try again.',
      accessDenied: 'You do not have permission to do this.',
      sessionExpired: 'Your session has ended. Please sign in again.',
      unexpected: 'Something went wrong. Please try again.',
      retry: 'Try again',
    },
  }
  
  export type Messages = typeof en;
  export default en