import { StatusBar, StyleSheet, Text, View } from 'react-native';

export function App() {
  return (
    <View style={styles.container}>
      <StatusBar barStyle="dark-content" />
      <Text accessibilityRole="header" style={styles.title}>
        Gestion associative
      </Text>
      <Text style={styles.subtitle}>Socle technique — espace en construction.</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    alignItems: 'center',
    flex: 1,
    justifyContent: 'center',
    padding: 24,
  },
  title: {
    fontSize: 24,
    fontWeight: '600',
  },
  subtitle: {
    marginTop: 8,
    textAlign: 'center',
  },
});

export default App;
